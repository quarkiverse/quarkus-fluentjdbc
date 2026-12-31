package io.quarkiverse.timesheet.rest.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Positive;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;

import java.time.LocalDate;

/**
 * The parameters to query the timesheet of a user. A missing bound is an open end; a single day is requested with from == to.
 */
public record TimesheetQuery(
        @RestPath @Positive int userId,
        @RestQuery LocalDate from,
        @RestQuery LocalDate to) {

    private static final LocalDate MIN_DATE = LocalDate.of(1900, 1, 1);
    private static final LocalDate MAX_DATE = LocalDate.of(9999, 12, 31);

    @JsonIgnore
    @AssertTrue(message = "'from' must not be after 'to'")
    public boolean isValidPeriod() {
        return from == null || to == null || !from.isAfter(to);
    }

    @JsonIgnore
    public LocalDate start() {
        return from == null ? MIN_DATE : from;
    }

    @JsonIgnore
    public LocalDate end() {
        return to == null ? MAX_DATE : to;
    }
}
