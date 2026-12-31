# timesheet-fluentjdbc

A time registration demo built with the quarkus-fluentjdbc extension.

Users register the hours they worked per project per day. The schema is created by `src/main/resources/import.sql`:

- `users`: the users of the system
- `projects`: the projects users work for
- `timesheet_entries`: hours per user, project and day (one entry per user, project and day)

> `import.sql` is executed on every startup and **drops and recreates** the tables, including the sample data.

## Running the application in dev mode

Requirements: Java 25, Maven and Docker (PostgreSQL is started by Quarkus Dev Services on port 5431).

First build the whole project with:

```shell script
mvn clean install -DskipTests
```

Then inside the `examples/timesheet` folder run the application in dev mode with:

```shell script
mvn quarkus:dev
```

## Trying it out

Check the OpenAPI documentation at [http://localhost:8080/q/swagger-ui](http://localhost:8080/q/swagger-ui).

Or run these examples using [HTTPie](https://httpie.io):

```shell script
# users and projects
http :8080/users
http :8080/projects

# register 8 hours for user 1 on project 1
http -a anna:anna123 POST :8080/timesheet userId=1 projectId=1 workDate=2026-01-07 hours=8 description="Demo"

# entries and totals per project of a user, optionally limited with from/to
http -a anna:anna123 :8080/timesheet/users/1 from==2026-01-05 to==2026-01-07
http -a anna:anna123 :8080/timesheet/users/1/totals
```

The users are defined in `src/main/resources/application.properties`.
