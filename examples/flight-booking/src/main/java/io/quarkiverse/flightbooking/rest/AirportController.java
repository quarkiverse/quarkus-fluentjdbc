package io.quarkiverse.flightbooking.rest;

import io.quarkiverse.flightbooking.repository.AirportRepository;
import io.quarkiverse.flightbooking.repository.model.AirportEntity;
import io.quarkiverse.fluentjdbc.runtime.repository.Sort;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.Path;
import org.jboss.resteasy.reactive.RestPath;

import java.util.List;

@Path("/airports")
public class AirportController {

    @Inject
    AirportRepository repository;

    @GET
    public List<AirportEntity> findAll() {
        return this.repository.findAll(Sort.by("code"));
    }

    @GET
    @Path("/{code}")
    public AirportEntity find(@RestPath String code) {
        return this.repository.findById(code).orElseThrow(() -> new NotFoundException("Airport %s does not exist".formatted(code)));
    }
}
