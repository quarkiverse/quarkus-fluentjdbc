package io.quarkiverse.flightbooking.repository;

import io.quarkiverse.fluentjdbc.runtime.repository.FluentRepository;
import io.quarkiverse.flightbooking.repository.model.AirportEntity;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class AirportRepository extends FluentRepository<AirportEntity, String> {

    public AirportRepository() {
        super("airports", "code");
    }
}
