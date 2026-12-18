# Quarkus FluentJdbc

Quarkus 4 extension for FluentJdbc, targeting Java 21. JDBC initialization and reflection-free generated mapper registration.

Note: 
- This version 2.x, is not backwards compatible with version 1.0.0.
- `RecordMapper` has been removed. Use `@Inject ObjectMappers` instead, this one can map records and objects. 

See also the examples folder for usage.

The documentation is in the [docs](./docs/modules/ROOT/pages/index.adoc) folder.
