package io.quarkiverse.flightbooking.repository.model;

/**
 * A passenger on a booking, keyed by {@code {PNR}-{n}}, e.g. {@code K7QX2M-1}.
 */
public record TicketEntity(String id, String pnr, String flightInstanceId, String passengerName, String seatNo) {
}
