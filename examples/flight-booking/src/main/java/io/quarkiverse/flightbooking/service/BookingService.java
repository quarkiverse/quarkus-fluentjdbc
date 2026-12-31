package io.quarkiverse.flightbooking.service;

import io.quarkiverse.flightbooking.repository.AircraftRepository;
import io.quarkiverse.flightbooking.repository.BookingRepository;
import io.quarkiverse.flightbooking.repository.FlightInstanceRepository;
import io.quarkiverse.flightbooking.repository.TicketRepository;
import io.quarkiverse.flightbooking.rest.dto.BookingPOST;
import io.quarkiverse.flightbooking.rest.dto.BookingView;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.NotFoundException;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.HashSet;

@ApplicationScoped
public class BookingService {

    private static final String PNR_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int PNR_LENGTH = 6;

    private final SecureRandom random = new SecureRandom();

    @Inject
    FlightInstanceRepository flights;

    @Inject
    AircraftRepository aircraft;

    @Inject
    BookingRepository bookings;

    @Inject
    TicketRepository tickets;

    public String book(BookingPOST request) {
        var flight = this.flights.findById(request.flightInstanceId()).orElseThrow(() -> new NotFoundException("Flight %s does not exist".formatted(request.flightInstanceId())));
        if (!flight.isBookable(Instant.now())) {
            throw new BadRequestException("Flight %s is not open for booking".formatted(flight.id()));
        }
        validateSeats(request, flight.aircraftRegistration());

        var pnr = newPnr();
        this.bookings.query().transaction().inNoResult(() -> {
            this.bookings.insert(request.toBooking(pnr));
            request.toTickets(pnr).forEach(this.tickets::insert);
        });
        Log.infof("Booking %s created for flight %s with seats %s", pnr, flight.id(), request.seats());
        return pnr;
    }

    public BookingView find(String pnr) {
        var booking = this.bookings.findById(pnr).orElseThrow(() -> new NotFoundException("Booking %s does not exist".formatted(pnr)));
        var flight = this.flights.findById(booking.flightInstanceId()).orElseThrow();
        return BookingView.of(booking, flight, this.tickets.findByPnr(pnr));
    }

    /**
     * Cancels the booking and releases its seats; cancelling a cancelled booking changes nothing.
     */
    public void cancel(String pnr) {
        if (!this.bookings.existsById(pnr)) {
            throw new NotFoundException("Booking %s does not exist".formatted(pnr));
        }
        this.bookings.query().transaction().inNoResult(() -> {
            this.tickets.deleteBy("pnr = ?", pnr);
            this.bookings.cancel(pnr);
        });
        Log.infof("Booking %s cancelled", pnr);
    }

    private void validateSeats(BookingPOST request, String aircraftRegistration) {
        var seats = this.aircraft.findById(aircraftRegistration).orElseThrow().seats();
        var requested = new HashSet<String>();
        for (var seat : request.seats()) {
            if (!seats.contains(seat)) {
                throw new BadRequestException("Seat %s does not exist on aircraft %s".formatted(seat, aircraftRegistration));
            }
            if (!requested.add(seat)) {
                throw new BadRequestException("Seat %s is requested more than once".formatted(seat));
            }
        }
    }

    private String newPnr() {
        String pnr;
        do {
            var chars = new char[PNR_LENGTH];
            for (var i = 0; i < PNR_LENGTH; i++) {
                chars[i] = PNR_ALPHABET.charAt(this.random.nextInt(PNR_ALPHABET.length()));
            }
            pnr = new String(chars);
        } while (this.bookings.existsById(pnr));
        return pnr;
    }
}
