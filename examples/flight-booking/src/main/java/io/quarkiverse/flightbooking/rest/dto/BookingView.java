package io.quarkiverse.flightbooking.rest.dto;

import io.quarkiverse.flightbooking.repository.model.BookingEntity;
import io.quarkiverse.flightbooking.repository.model.FlightInstanceEntity;
import io.quarkiverse.flightbooking.repository.model.TicketEntity;

import java.time.Instant;
import java.util.List;

/**
 * A booking with its tickets and the total price.
 */
public record BookingView(String pnr, String flightInstanceId, String contactEmail, String status, Instant createdAt, List<Ticket> tickets,
        int totalPriceCents) {

    public record Ticket(String id, String passengerName, String seat) {
    }

    public static BookingView of(BookingEntity booking, FlightInstanceEntity flight, List<TicketEntity> tickets) {
        var views = tickets.stream().map(ticket -> new Ticket(ticket.id(), ticket.passengerName(), ticket.seatNo())).toList();
        return new BookingView(booking.pnr(), booking.flightInstanceId(), booking.contactEmail(), booking.status(), booking.createdAt(), views,
                flight.priceCents() * views.size());
    }
}
