package io.quarkiverse.flightbooking.rest.dto;

import io.quarkiverse.flightbooking.repository.model.BookingEntity;
import io.quarkiverse.flightbooking.repository.model.TicketEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.stream.IntStream;

/**
 * A request to book seats for one or more passengers on a flight instance, e.g. {@code AMS-20260715-KL0641}.
 */
public record BookingPOST(
        @NotBlank @Pattern(regexp = "[A-Z]{3}-\\d{8}-[A-Z0-9]+", message = "must be a flight instance id, e.g. AMS-20260715-KL0641") String flightInstanceId,
        @NotBlank @Email String contactEmail,
        @NotEmpty @Size(max = 9) List<@NotNull @Valid Passenger> passengers) {

    public record Passenger(
            @NotBlank @Size(max = 80) String name,
            @NotBlank @Pattern(regexp = "\\d{1,2}[A-K]", message = "must be a seat like 12A") String seat) {
    }

    public BookingEntity toBooking(String pnr) {
        return new BookingEntity(pnr, flightInstanceId, contactEmail, BookingEntity.CONFIRMED, null);
    }

    public List<TicketEntity> toTickets(String pnr) {
        return IntStream.range(0, passengers.size())
                .mapToObj(i -> new TicketEntity("%s-%d".formatted(pnr, i + 1), pnr, flightInstanceId, passengers.get(i).name(), passengers.get(i).seat()))
                .toList();
    }

    public List<String> seats() {
        return passengers.stream().map(Passenger::seat).toList();
    }
}
