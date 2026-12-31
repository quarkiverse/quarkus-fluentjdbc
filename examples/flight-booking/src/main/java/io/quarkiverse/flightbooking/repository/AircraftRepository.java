package io.quarkiverse.flightbooking.repository;

import io.quarkiverse.fluentjdbc.runtime.repository.FluentRepository;
import io.quarkiverse.flightbooking.repository.model.AircraftEntity;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class AircraftRepository extends FluentRepository<AircraftEntity, String> {

    public AircraftRepository() {
        super("aircraft", "registration");
    }
}
