package io.quarkiverse.flightbooking.repository.model;

import java.time.Instant;

/**
 * A dated flight, keyed by {@code {ORIGIN}-{yyyyMMdd}-{flightNumber}}, e.g. {@code AMS-20260715-KL0641}.
 * The origin and destination are denormalised from the schedule, so departures and arrivals are found without a join.
 */
public record FlightInstanceEntity(String id, String flightId, String flightNumber, String origin, String destination, Instant departureAt, Instant arrivalAt,
        String aircraftRegistration, Integer capacity, Integer priceCents, String status) {

    public static final String SCHEDULED = "SCHEDULED";
    public static final String CANCELLED = "CANCELLED";

    public boolean isBookable(Instant now) {
        return SCHEDULED.equals(this.status) && this.departureAt.isAfter(now);
    }
}
