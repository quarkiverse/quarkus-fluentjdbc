# Architectural decisions

## Index

- [ADR-01: Only `ObjectMappers.forClass`, reflection free, for records and regular classes](#adr-01-only-objectmappersforclass-reflection-free-for-records-and-regular-classes)
- [ADR-02: Reflection-free DTO parameter readers](#adr-02-reflection-free-dto-parameter-readers)
- [ADR-03: Standard-SQL repositories](#adr-03-standard-sql-repositories)
- [ADR-04: Quarkus 4 services instead of recorders](#adr-04-quarkus-4-services-instead-of-recorders)

## ADR-01: Only `ObjectMappers.forClass`, reflection free, for records and regular classes

`objectMappers.forClass(X.class)` is the only mapping API of the extension. It maps records and regular classes (POJO's) without
reflection at runtime. This supersedes two earlier decisions: `RecordMapper` (`new RecordMapper<>(X.class)`, records only) and the
record prologue in `ObjectMappers.forClass`. `RecordMapper` and `columnNames()` are removed.

How it works:
- `ObjectMapperCallSites` scans (ASM) the application classes for `forClass(X.class)`, with a class literal directly before the invoke.
- `ObjectMapperGenerator` (Gizmo 2) generates one `X$$FluentJdbcMapper` per class, implementing `GeneratedMapper`. It reads the columns
  with the extractors of the `ObjectMappers` instance and calls the canonical constructor (record) or the no-arg constructor and sets
  the fields (class). The rules replicate FluentJdbc 1.8.3 (`ObjectMapper`): inherited fields, `wasNull` handling, `Optional`,
  field and column names compared through the same converter.
- `FieldAccessTransformer` opens private fields and constructors to the generated mapper (package
  private in the same package, public otherwise). Final instance fields are not changed; mapping such POJOs fails the build.
- `ObjectMappersTransformer` replaces the body of `ObjectMappers.forClass(Class)` with a call to `GeneratedMappers.forClass(...)`, which looks
  the generated mapper up in `MapperRegistry` and caches the result per `ObjectMappers` instance. This also works for a user's own `@Produces ObjectMappers`.
- Static-init services register the generated mappers before Arc starts and unregister them on shutdown.
- `ObjectMappersProducer` is a `@Reserve @Priority(0)` producer built from `quarkus.fluentjdbc.object-mappers.ignored-characters` (default `_`), the
  characters removed from field and column names before they are compared.

Alternatives that were rejected:
- Keeping `RecordMapper` next to `forClass`: two APIs for the same thing; one is simpler for users.
- An annotation per class: the usage in code already says which classes are mapped.
- A `@DefaultBean` subtype or wrapper of `ObjectMappers`: impossible (private constructor, no interface) and it would not apply to a user's `@Produces`.
- A reflective fallback for a dynamic `Class`: it would make the "reflection free" guarantee conditional (and break native mode silently).

Consequences:
- The class must be a class literal in the application. A dynamic `Class` fails at runtime with an `IllegalArgumentException` that mentions
  "class literal"; there is no fallback to reflection. Build errors: private record/enclosing class/constructor, interface, enum, abstract class,
  no no-arg constructor, superclass outside the index or inaccessible.
- Missing columns leave a field untouched (POJO) or give `null`/`0`/`Optional.empty()` (record), as FluentJdbc does for POJO's.
- Types without a FluentJdbc extractor (`byte`, `char`, enums, `UUID`, `OffsetDateTime`) are read with `getObject` and a cast; otherwise the
  user registers an extractor in an own `ObjectMappers`. This is less than the old `RecordMapper` supported.
- The transformations depend on FluentJdbc 1.8.3 internals (`ObjectMappers.forClass`, the `mappers` field); re-check on upgrade.

## ADR-02: Reflection-free DTO parameter readers

`@DtoParam` is the build-time marker for parameters that receive DTO values. `DtoCallSites` scans application bytecode to determine the
static type of an argument passed to a method with a `@DtoParam` parameter. It does not track `Object`, `null`, or values
whose type is ambiguous; such call sites fail the build. `DtoReaderProcessor` generates a `GeneratedDtoReader` for each statically known, readable record or regular
class and registers it during static initialization.

How it works:
- The generated reader exposes field/component names and reads their values directly from the DTO. It unwraps `Optional` and converts
  enums to their names, matching `DtoParams.toMap` and named query parameter behavior.
- `FieldAccessTransformer` opens private or inherited fields and constructors that the generated reader must access.
- `DtoParams.toMap` accepts `JsonObject` and `Map` as they are, otherwise it looks up the runtime type in `DtoReaderRegistry`. When no
  reader was generated it throws `IllegalArgumentException`. There is no Jackson fallback.
- Repository entities are included in the reader set even when they are not used by a direct `@DtoParam` call, because repository CRUD
  and updates need to read entity and patch DTO values.

Consequences:
- Breaking: a DTO argument declared as `Object`, a generic type or `null`, and an unreadable type, fails the build instead of falling
  back to Jackson. Jackson annotations are ignored; names come from record components and fields.
- Repository `Map` and `JsonObject` projections return camelCase keys, like records, and need no generated mapper.
- Records must be readable from their own package; regular classes must not be abstract, interfaces, enums, private, or inaccessible.
- Dynamic named parameters are matched by DTO field name independently of declaration order; names may be repeated.

## ADR-03: Standard-SQL repositories

`FluentRepository<T, ID>` is the repository base for application CRUD. A direct subclass is an application CDI bean and declares the entity
and id types concretely plus the table and id-column names.

How it works:
- `FluentRepositoryProcessor` finds direct repository subclasses, validates the concrete entity type and registers that entity class
  by repository name in `RepositoryRegistry` during static initialization.
- `FluentRepository` resolves entity metadata from the generated DTO reader and `ObjectMappers` without reflective generic-signature
  inspection. Entity property names are converted to snake-case database columns, and sort, keyset and id properties are checked against
  the entity fields.
- Repository operations use portable SQL for find, insert, update, delete, count, sorting and offset/keyset paging. Dynamic criteria
  clauses are application-authored and named DTO parameter values are matched by name.
- Generated repository queries do not handle joins or vendor-specific features. Custom joins use `query()` and `mapper()` and
  `distinct` removes duplicate parent rows; database-specific generated keys are handled by `insert(dto, mapper)`.
- Projection class literals are discovered at build time and use the same generated mappers as `forClass`. Repository reads
  select only projection columns, plus keyset sort columns needed to build a cursor. Projection fields are matched against
  entity columns using the configured mapper converter; other fields resolve to snake-case table columns.

Consequences:
- Repository subclasses must extend `FluentRepository<Entity, Id>` directly, with concrete type arguments. The entity must be record or
  regular-class-readable and is also used to generate entity/object-mapping support at build time.
- Sorting and keyset names are request-safe because they must name an entity field or its generated snake-case column
  (`lastName` or `last_name`); the name is looked up in the entity metadata and only the known column reaches the SQL. Keyset
  cursors always use property names. Keyset paging requires the selected sort columns to uniquely identify a row.
- The repository deliberately has no vendor-neutral upsert or `RETURNING` abstraction. It provides only database-independent SQL.

## ADR-04: Quarkus 4 services instead of recorders

Quarkus 4 deprecates `@Record`, `@Recorder` and their recorder context APIs. Initialization uses `ServiceRegistrar`, with
explicit lifecycle dependencies rather than recorder proxies:
- FluentJdbc is a runtime service that requires `ArcContainer` and starts after the data phase. The synthetic singleton bean
  reads its service value, preserving datasource, configuration and custom handler/listener/parameter-setter lookup.
- Repository entity registrations and DTO reader registrations use static-init services, before Arc starts. Repository entities are
  resolved through `RepositoryRegistry` and generated DTO values through `DtoReaderRegistry`.
- Each generated mapper has a static-init service ordered before Arc, making mapping available during bean initialization.
  `StartContext.onStop` unregisters only that service's mapper, so stopping an old registration cannot remove a replacement.
- Mapper classes do not exist in the deployment classloader. A captured `DynamicConstantDesc` describes their constructor;
  Quarkus emits it as a JVM dynamic constant in the runtime service action. This constructs the generated mapper without
  reflective constructor lookup or a deprecated recorder bridge.
- The full `GeneratedClassGizmo2Adaptor` constructor forwards generated classes, resources, service providers and constant
  bootstraps, retaining the native-image metadata.

The runtime helper classes retain their existing names, but no longer use recorder annotations or `RuntimeValue` wrappers.

## ADR-05: Repository updates: statement fragments and dynamic updates

- `update(String, Object...)` and `update(String, Map)` take either a complete `update ...` statement, which runs as it is and may
  target any table, or the part after the table name, with an optional leading `set`. The statement is application-authored SQL.
- A list for `in` is expanded by FluentJdbc only for named parameters, so it is written as `name in (:names)` with the Map overload.
  The extension adds no expansion of its own.
- The former `update(id, dto)` is `updateDynamic(id, dto)`: it writes only non-null fields. `updateDynamic(List, where, dto)` and
  `updateDynamic(DynamicQuery.UpdateQuery)` reuse `DynamicQuery.UpdateQuery` for clause selection; a missing where updates every row.
- `mapper(Class)` gives custom queries a generated mapper for another type; the class literal is found at build time like `forClass`.
- `insertAll` is unchanged.

## ADR-06: FluentRepository delegates to package-private helpers

`FluentRepository` stays the only public API (the build-time call-site matchers depend on its names and descriptors), but no longer
holds all logic itself:
- `EntityMetadata` holds the entity's column/property mapping, the SQL-name validation and `Sort` to `order by` translation.
- `KeysetPager` holds the keyset paging (`findAllKeyset*`), using the repository's query, mapper and metadata.
- Helpers are package-private and created lazily by the repository; further extraction (projections, SQL building) follows the same pattern.

## ADR-07: Repository code lives in `runtime.repository`

All FluentRepository-related runtime code moved to `io.quarkiverse.fluentjdbc.runtime.repository`: `FluentRepository`,
`EntityMetadata`, `KeysetPager`, `PagingDialect`, `QueryParamNamer`, `Page`, `Slice`, `Sort`, `QueryOperator`, `DynamicQuery`,
`RepositoryRegistry` and `RepositoryRecorder`. Mappers, DTO readers, config and their recorders stay in `runtime`.
- This is a breaking import change for users; no shims remain in the old package.
- Members that cross the package boundary were widened to `public`: `GeneratedObjectMapper` (class, `fieldNames`, `matches`,
  `readFields`), `DtoParams.toParameter` and `DtoReaderRegistry.find`.
- Build-time call-site matchers match on the new owner and descriptors (`runtime/repository/...`).
