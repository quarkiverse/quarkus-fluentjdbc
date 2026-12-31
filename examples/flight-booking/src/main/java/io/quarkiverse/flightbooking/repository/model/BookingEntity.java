package io.quarkiverse.flightbooking.repository.model;

import java.time.Instant;

/**
 * A booking, keyed by its 6 character PNR, e.g. {@code K7QX2M}.
 */
public record BookingEntity(String pnr, String flightInstanceId, String contactEmail, String status, Instant createdAt) {

    public static final String CONFIRMED = "CONFIRMED";
    public static final String CANCELLED = "CANCELLED";
}
