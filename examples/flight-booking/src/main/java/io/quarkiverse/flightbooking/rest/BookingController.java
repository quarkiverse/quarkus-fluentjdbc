package io.quarkiverse.flightbooking.rest;

import io.quarkiverse.flightbooking.rest.dto.BookingPOST;
import io.quarkiverse.flightbooking.rest.dto.BookingView;
import io.quarkiverse.flightbooking.service.BookingService;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import java.net.URI;

@Path("/bookings")
public class BookingController {

    @Inject
    BookingService service;

    @POST
    public RestResponse<Void> book(@Valid BookingPOST request) {
        var pnr = this.service.book(request);
        return RestResponse.created(URI.create("/bookings/" + pnr));
    }

    @GET
    @Path("/{pnr}")
    public BookingView find(@RestPath String pnr) {
        return this.service.find(pnr);
    }

    @DELETE
    @Path("/{pnr}")
    public RestResponse<Void> cancel(@RestPath String pnr) {
        this.service.cancel(pnr);
        return RestResponse.noContent();
    }
}
