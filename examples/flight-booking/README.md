# flight-booking-fluentjdbc

A flight booking demo built with the quarkus-fluentjdbc extension. It shows how **smart primary keys** avoid joins.

The schema is created by `src/main/resources/import.sql`:

- `airports`: IATA code (`AMS`), name, city, country, timezone
- `aircraft`: registration (`PH-BXA`), model and seat layout (rows x letters)
- `flights`: the recurring schedule, e.g. `AMS-KL0641` departs Amsterdam every day at 07:20
- `flight_instances`: a flight on a given day, e.g. `AMS-20260715-KL0641`, with aircraft, capacity, price and status
- `bookings`: a reservation identified by a 6-character PNR (`K7QX2M`)
- `tickets`: one passenger and seat per ticket (`K7QX2M-1`); a seat can only be sold once per flight instance

> `import.sql` is executed on every startup and **drops and recreates** the tables, including the sample data.

## Smart keys

| Entity          | Key                   | Pattern                   | Tells you                    |
|-----------------|-----------------------|---------------------------|------------------------------|
| Flight          | `AMS-KL0641`          | `{origin}-{flightNumber}` | where the flight departs     |
| Flight instance | `AMS-20260715-KL0641` | `{origin}-{yyyyMMdd}-{flightNumber}` | origin and departure day |
| Ticket          | `K7QX2M-1`            | `{pnr}-{n}`               | the booking it belongs to    |

A `CHECK` constraint in `import.sql` keeps the key and the origin column consistent. The keys are used like this:

- Departures of an airport on a day: `id LIKE 'AMS-20260715-%'`, no join with `airports`
- Weekly schedule of an airport: `id LIKE 'AMS-%'`
- Arrivals use the `destination` column, because the key only describes the departure
- The seat availability is calculated from the tickets, which carry `flight_instance_id` themselves

## Running the application in dev mode

Requirements: Java 25, Maven and Docker (PostgreSQL is started by Quarkus Dev Services on port 5433).

First build the whole project with:

```shell script
mvn clean install -DskipTests
```

Then inside the `examples/flight-booking` folder run the application in dev mode with:

```shell script
mvn quarkus:dev
```

## Trying it out

Check the OpenAPI documentation at [http://localhost:8080/q/swagger-ui](http://localhost:8080/q/swagger-ui).

Or run these examples using [HTTPie](https://httpie.io):

```shell script
# airports and the recurring schedule of Amsterdam
http :8080/airports
http :8080/schedule/AMS

# departure and arrival board (date defaults to today)
http :8080/flights/departures/AMS date==2026-07-15
http :8080/flights/arrivals/LHR date==2026-07-15

# one flight and its seat map
http :8080/flights/AMS-20260715-KL0641
http :8080/flights/AMS-20260715-KL0641/seats

# book two seats, the PNR is in the Location header
http POST :8080/bookings flightInstanceId=AMS-20260715-KL0641 contactEmail=anna@example.com \
  passengers:='[{"name":"Anna","seat":"10A"},{"name":"Bram","seat":"10B"}]'

# look up and cancel a booking (cancelling releases the seats)
http :8080/bookings/K7QX2M
http DELETE :8080/bookings/K7QX2M
```

The sample data contains flights for the next 14 days starting tomorrow, so use a date in that range.
Booking an already taken seat returns `409 Conflict`.
