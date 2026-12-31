package io.quarkiverse.flightbooking.rest.dto;

import java.time.Instant;

/**
 * A flight as shown on a departures or arrivals board.
 */
public record DepartureView(String id, String flightNumber, String origin, String destination, Instant departureAt, Instant arrivalAt, String status,
        Integer priceCents, Integer seatsAvailable) {
}
