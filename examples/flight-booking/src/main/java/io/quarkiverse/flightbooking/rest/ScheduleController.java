package io.quarkiverse.flightbooking.rest;

import io.quarkiverse.flightbooking.repository.FlightRepository;
import io.quarkiverse.flightbooking.repository.model.FlightEntity;
import jakarta.inject.Inject;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import org.jboss.resteasy.reactive.RestPath;

import java.util.List;

@Path("/schedules")
public class ScheduleController {

    @Inject
    FlightRepository repository;

    @GET
    @Path("/{airport}")
    public List<FlightEntity> departing(@RestPath @Pattern(regexp = "[A-Z]{3}", message = "must be an IATA airport code, e.g. AMS") String airport) {
        return this.repository.findDeparting(airport);
    }
}
