package io.quarkiverse.flightbooking.rest;

import io.quarkiverse.flightbooking.repository.FlightInstanceRepository;
import io.quarkiverse.flightbooking.rest.dto.DepartureView;
import io.quarkiverse.flightbooking.rest.dto.FlightQuery;
import io.quarkiverse.flightbooking.rest.dto.SeatMap;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.BeanParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.Path;
import org.jboss.resteasy.reactive.RestPath;

import java.util.List;

@Path("/flights")
public class FlightController {

    @Inject
    FlightInstanceRepository repository;

    @GET
    @Path("/departures/{airport}")
    public List<DepartureView> departures(@BeanParam @Valid FlightQuery query) {
        return this.repository.departures(query);
    }

    @GET
    @Path("/arrivals/{airport}")
    public List<DepartureView> arrivals(@BeanParam @Valid FlightQuery query) {
        return this.repository.arrivals(query);
    }

    @GET
    @Path("/{instanceId}")
    public DepartureView find(@RestPath String instanceId) {
        return this.repository.board(instanceId).orElseThrow(() -> new NotFoundException("Flight %s does not exist".formatted(instanceId)));
    }

    @GET
    @Path("/{instanceId}/seats")
    public SeatMap seats(@RestPath String instanceId) {
        return this.repository.seatMap(instanceId).orElseThrow(() -> new NotFoundException("Flight %s does not exist".formatted(instanceId)));
    }
}
