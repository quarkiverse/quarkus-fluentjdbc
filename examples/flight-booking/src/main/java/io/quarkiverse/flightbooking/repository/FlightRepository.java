package io.quarkiverse.flightbooking.repository;

import io.quarkiverse.fluentjdbc.runtime.repository.FluentRepository;
import io.quarkiverse.fluentjdbc.runtime.repository.Sort;
import io.quarkiverse.flightbooking.repository.model.FlightEntity;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

@ApplicationScoped
public class FlightRepository extends FluentRepository<FlightEntity, String> {

    public FlightRepository() {
        super("flights", "id");
    }

    /**
     * The schedule of an airport, a prefix scan on the smart key: {@code id LIKE 'AMS-%'}.
     */
    public List<FlightEntity> findDeparting(String airport) {
        return findBy(Sort.by("departureTime"), "id LIKE ?", airport + "-%");
    }
}
