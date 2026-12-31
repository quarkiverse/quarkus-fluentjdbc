package io.quarkiverse.flightbooking.rest.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.Pattern;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * The parameters to query the departures or arrivals of an airport on a local date. A missing date is today.
 */
public record FlightQuery(
        @RestPath @Pattern(regexp = "[A-Z]{3}", message = "must be an IATA airport code, e.g. AMS") String airport,
        @RestQuery LocalDate date) {

    @JsonIgnore
    public LocalDate dateOrToday() {
        return date == null ? LocalDate.now() : date;
    }

    /**
     * The prefix of the smart key of the flight instances departing from the airport on the date, e.g. {@code AMS-20260715-}.
     */
    @JsonIgnore
    public String departurePrefix() {
        return "%s-%s-".formatted(airport, DateTimeFormatter.BASIC_ISO_DATE.format(dateOrToday()));
    }
}
