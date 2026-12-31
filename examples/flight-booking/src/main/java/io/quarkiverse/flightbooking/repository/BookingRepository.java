package io.quarkiverse.flightbooking.repository;

import io.quarkiverse.flightbooking.repository.model.BookingEntity;
import io.quarkiverse.fluentjdbc.runtime.repository.FluentRepository;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class BookingRepository extends FluentRepository<BookingEntity, String> {

    public BookingRepository() {
        super("bookings", "pnr");
    }

    public long cancel(String pnr) {
        return update("status = ? WHERE pnr = ? AND status = ?", BookingEntity.CANCELLED, pnr, BookingEntity.CONFIRMED).affectedRows();
    }
}
