package io.quarkiverse.timesheet.repository.model;

import io.quarkus.resteasy.reactive.jackson.SecureField;

import java.math.BigDecimal;
import java.time.LocalDate;

public record TimesheetEntity(
        @SecureField(rolesAllowed = "admin") Integer id,
        Integer projectId,
        Integer userId,
        LocalDate workDate,
        BigDecimal hours,
        String description) {
}
