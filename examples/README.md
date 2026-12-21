# Example usage of FluentJdbc (Runtime)

To start the application run:
> mvn quarkus:dev

Then open the Swagger UI and run some of the endpoints:
> http://localhost:8080/q/swagger-ui

And check the console for log statements.

## Domain model

The application will startup `fruit`, `farmer` and `fruit_farmer` tables with Liquibase and seed 20 fruit varieties,
1000 farmers and three fruit-farmer relationships per farmer for trying the REST endpoints.

`fruit` has a many-to-many relationship with `farmer` via the `fruit_farmer` table.

## Showcase endpoints

Besides the basic CRUD, `FruitResource` shows more repository features:

| Endpoint                     | Feature                                                                                              |
|------------------------------|------------------------------------------------------------------------------------------------------|
| `GET /fruits/summary`        | projection to a record (`findAll(Sort, Class)`)                                                      |
| `GET /fruits/summary/map`    | projection directly to a `Map` (camelCase keys)                                                      |
| `GET /fruits/summary/json`   | projection directly to a `JsonObject`                                                                |
| `GET /fruits/search/map`     | search with a `Map` as criteria; `null` values are skipped                                           |
| `GET /fruits/with-farmers`   | custom join query where `distinct(...)` removes duplicate fruits                                     |
| `GET /fruits/farmers/{farmerId}/fruits` | join a farmer's fruits and map the farmer and fruit names to a record                     |
| `GET /fruits/keyset`         | keyset pagination, forward (`after`) and backward (`before`)                                         |
| `POST /fruits/batch`         | batch insert of a JSON array via native `query().batch(...)`, atomic through `query().transaction()` |
| `GET /fruits/search/dynamic` | `DynamicQuery`                                                                                       |

## Native Compilation (GraalVM)

To compile the project into a native binary use:

> mvn clean package -Pnative
