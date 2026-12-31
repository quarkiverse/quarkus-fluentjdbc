package io.quarkiverse.flightbooking.repository.model;

import java.time.LocalTime;

/**
 * A recurring flight of the schedule, keyed by {@code {ORIGIN}-{flightNumber}}, e.g. {@code AMS-KL0641}.
 * The departure time is the local time at the origin.
 */
public record FlightEntity(String id, String flightNumber, String origin, String destination, LocalTime departureTime, Integer durationMinutes,
        Integer basePriceCents) {
}
