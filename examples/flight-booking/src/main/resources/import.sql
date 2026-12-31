DROP TABLE IF EXISTS tickets;
DROP TABLE IF EXISTS bookings;
DROP TABLE IF EXISTS flight_instances;
DROP TABLE IF EXISTS flights;
DROP TABLE IF EXISTS aircraft;
DROP TABLE IF EXISTS airports;

-- key: IATA code, e.g. AMS
CREATE TABLE airports
(
    code     VARCHAR(3) PRIMARY KEY CHECK (code ~ '^[A-Z]{3}$'),
    name     VARCHAR(80) NOT NULL,
    city     VARCHAR(60) NOT NULL,
    country  VARCHAR(60) NOT NULL,
    timezone VARCHAR(40) NOT NULL
);

-- key: registration, e.g. PH-BXA; the seat layout is rows 1..seat_rows times the letters in seat_letters
CREATE TABLE aircraft
(
    registration VARCHAR(10) PRIMARY KEY,
    model        VARCHAR(40) NOT NULL,
    seat_rows    INTEGER     NOT NULL CHECK (seat_rows BETWEEN 1 AND 60),
    seat_letters VARCHAR(10) NOT NULL CHECK (seat_letters ~ '^[A-K]+$')
);

-- the recurring schedule, key: {ORIGIN}-{FLIGHT NUMBER}, e.g. AMS-KL0641
-- all flights departing from Amsterdam: id LIKE 'AMS-%'
CREATE TABLE flights
(
    id                VARCHAR(16) PRIMARY KEY,
    flight_number     VARCHAR(8) NOT NULL,
    origin            VARCHAR(3) NOT NULL REFERENCES airports (code),
    destination       VARCHAR(3) NOT NULL REFERENCES airports (code),
    -- local time at the origin
    departure_time    TIME       NOT NULL,
    duration_minutes  INTEGER    NOT NULL CHECK (duration_minutes > 0),
    base_price_cents  INTEGER    NOT NULL CHECK (base_price_cents > 0),
    CONSTRAINT flights_origin_destination CHECK (origin <> destination),
    CONSTRAINT flights_smart_key CHECK (id = origin || '-' || flight_number)
);
CREATE INDEX flights_id_prefix ON flights (id text_pattern_ops);
CREATE INDEX flights_destination ON flights (destination);

-- a concrete, dated flight, key: {ORIGIN}-{LOCAL DEPARTURE DATE yyyyMMdd}-{FLIGHT NUMBER}, e.g. AMS-20260715-KL0641
-- all departures from Amsterdam: id LIKE 'AMS-%'; on a day: id LIKE 'AMS-20260715-%'
-- the arrivals are found with the denormalised destination, so no join with flights or airports is needed
CREATE TABLE flight_instances
(
    id                    VARCHAR(30) PRIMARY KEY,
    flight_id             VARCHAR(16)  NOT NULL REFERENCES flights (id),
    flight_number         VARCHAR(8)   NOT NULL,
    origin                VARCHAR(3)   NOT NULL REFERENCES airports (code),
    destination           VARCHAR(3)   NOT NULL REFERENCES airports (code),
    departure_at          TIMESTAMPTZ  NOT NULL,
    arrival_at            TIMESTAMPTZ  NOT NULL,
    aircraft_registration VARCHAR(10)  NOT NULL REFERENCES aircraft (registration),
    capacity              INTEGER      NOT NULL CHECK (capacity > 0),
    price_cents           INTEGER      NOT NULL CHECK (price_cents > 0),
    status                VARCHAR(10)  NOT NULL DEFAULT 'SCHEDULED' CHECK (status IN ('SCHEDULED', 'CANCELLED')),
    CONSTRAINT flight_instances_arrival_after_departure CHECK (arrival_at > departure_at),
    CONSTRAINT flight_instances_smart_key CHECK (id LIKE origin || '-%-' || flight_number)
);
CREATE INDEX flight_instances_id_prefix ON flight_instances (id text_pattern_ops);
CREATE INDEX flight_instances_arrivals ON flight_instances (destination, arrival_at);
CREATE INDEX flight_instances_flight ON flight_instances (flight_id);

-- key: PNR, 6 characters, e.g. K7QX2M
CREATE TABLE bookings
(
    pnr                VARCHAR(6) PRIMARY KEY CHECK (pnr ~ '^[A-Z0-9]{6}$'),
    flight_instance_id VARCHAR(30)  NOT NULL REFERENCES flight_instances (id),
    contact_email      VARCHAR(100) NOT NULL,
    status             VARCHAR(10)  NOT NULL DEFAULT 'CONFIRMED' CHECK (status IN ('CONFIRMED', 'CANCELLED')),
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX bookings_flight_instance ON bookings (flight_instance_id);
CREATE INDEX bookings_contact_email ON bookings (contact_email);

-- key: {PNR}-{n}, e.g. K7QX2M-1; the tickets of a cancelled booking are deleted, which frees their seats
CREATE TABLE tickets
(
    id                 VARCHAR(10) PRIMARY KEY,
    pnr                VARCHAR(6)   NOT NULL REFERENCES bookings (pnr),
    flight_instance_id VARCHAR(30)  NOT NULL REFERENCES flight_instances (id),
    passenger_name     VARCHAR(80)  NOT NULL,
    seat_no            VARCHAR(4)   NOT NULL,
    -- a seat is sold once per flight
    CONSTRAINT tickets_seat_unique UNIQUE (flight_instance_id, seat_no)
);
CREATE INDEX tickets_pnr ON tickets (pnr);

INSERT INTO airports (code, name, city, country, timezone)
VALUES ('AMS', 'Schiphol', 'Amsterdam', 'Netherlands', 'Europe/Amsterdam'),
       ('LHR', 'Heathrow', 'London', 'United Kingdom', 'Europe/London'),
       ('CDG', 'Charles de Gaulle', 'Paris', 'France', 'Europe/Paris'),
       ('FRA', 'Frankfurt Airport', 'Frankfurt', 'Germany', 'Europe/Berlin'),
       ('BCN', 'El Prat', 'Barcelona', 'Spain', 'Europe/Madrid'),
       ('JFK', 'John F. Kennedy', 'New York', 'United States', 'America/New_York');

INSERT INTO aircraft (registration, model, seat_rows, seat_letters)
VALUES ('PH-BXA', 'Boeing 737-800', 30, 'ABCDEF'),
       ('PH-BXB', 'Boeing 737-800', 30, 'ABCDEF'),
       ('PH-EZA', 'Embraer 190', 25, 'ABCD'),
       ('PH-BHA', 'Boeing 787-9', 40, 'ABCDEFGHJ');

INSERT INTO flights (id, flight_number, origin, destination, departure_time, duration_minutes, base_price_cents)
SELECT origin || '-' || flight_number, flight_number, origin, destination, departure_time, duration_minutes, base_price_cents
FROM (VALUES ('KL0641', 'AMS', 'LHR', TIME '07:20', 75, 12900),
             ('KL0642', 'LHR', 'AMS', TIME '09:05', 75, 12900),
             ('KL1233', 'AMS', 'CDG', TIME '12:40', 80, 9900),
             ('KL1234', 'CDG', 'AMS', TIME '14:30', 80, 9900),
             ('KL1773', 'AMS', 'BCN', TIME '10:15', 145, 14900),
             ('KL1774', 'BCN', 'AMS', TIME '13:30', 145, 14900),
             ('KL1851', 'AMS', 'FRA', TIME '18:00', 65, 8900),
             ('KL1852', 'FRA', 'AMS', TIME '20:10', 65, 8900),
             ('KL0643', 'AMS', 'JFK', TIME '11:00', 500, 52900),
             ('KL0644', 'JFK', 'AMS', TIME '22:30', 460, 49900)) AS f(flight_number, origin, destination, departure_time, duration_minutes, base_price_cents);

-- the next 14 days of every flight, on a fixed aircraft per flight
INSERT INTO flight_instances (id, flight_id, flight_number, origin, destination, departure_at, arrival_at, aircraft_registration, capacity, price_cents)
SELECT f.origin || '-' || to_char(d.day, 'YYYYMMDD') || '-' || f.flight_number,
       f.id,
       f.flight_number,
       f.origin,
       f.destination,
       ((d.day + f.departure_time) AT TIME ZONE a.timezone),
       ((d.day + f.departure_time) AT TIME ZONE a.timezone) + make_interval(mins => f.duration_minutes),
       ac.registration,
       ac.seat_rows * length(ac.seat_letters),
       f.base_price_cents
FROM flights f
         JOIN airports a ON a.code = f.origin
         CROSS JOIN (SELECT current_date + n AS day FROM generate_series(0, 13) AS n) AS d
         JOIN aircraft ac ON ac.registration = CASE WHEN f.destination = 'JFK' OR f.origin = 'JFK' THEN 'PH-BHA'
                                                    WHEN f.flight_number IN ('KL0641', 'KL0642') THEN 'PH-BXA'
                                                    WHEN f.flight_number IN ('KL1233', 'KL1234') THEN 'PH-BXB'
                                                    ELSE 'PH-EZA' END;

INSERT INTO bookings (pnr, flight_instance_id, contact_email)
VALUES ('K7QX2M', 'AMS-' || to_char(current_date + 1, 'YYYYMMDD') || '-KL0641', 'anna.devries@example.com');
INSERT INTO tickets (id, pnr, flight_instance_id, passenger_name, seat_no)
VALUES ('K7QX2M-1', 'K7QX2M', 'AMS-' || to_char(current_date + 1, 'YYYYMMDD') || '-KL0641', 'Anna de Vries', '12A'),
       ('K7QX2M-2', 'K7QX2M', 'AMS-' || to_char(current_date + 1, 'YYYYMMDD') || '-KL0641', 'Bram de Vries', '12B');
