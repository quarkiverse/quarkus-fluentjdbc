# Quarkus FluentJdbc

Quarkus 4 extension for FluentJdbc, targeting Java 21. JDBC initialization and reflection-free generated mapper registration
use the [Quarkus service lifecycle](https://quarkus.io/guides/recorders-to-services-migration).

This version 2.0.0, is not backwards compatible with version 1.0.0. 

Don't use `RecordMapper` anymore. Use `@Inject ObjectMappers` instead, this one can map records and objects. 

See also the examples folder for usage.

The documentation is in the [docs](./docs/modules/ROOT/pages/index.adoc) folder.

## Formatting

Before committing, format Java sources and sort imports across all modules from the project root:

```shell
mvn process-sources
```

Commit the resulting changes. To check formatting and imports without modifying files, as CI does, run:

```shell
mvn process-sources -Dno-format
```