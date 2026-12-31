package io.quarkiverse.flightbooking.repository;

import io.quarkiverse.fluentjdbc.runtime.repository.FluentRepository;
import io.quarkiverse.fluentjdbc.runtime.repository.Sort;
import io.quarkiverse.flightbooking.repository.model.TicketEntity;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

@ApplicationScoped
public class TicketRepository extends FluentRepository<TicketEntity, String> {

    public TicketRepository() {
        super("tickets", "id");
    }

    public List<TicketEntity> findByPnr(String pnr) {
        return findBy(Sort.by("id"), "pnr = ?", pnr);
    }
}
