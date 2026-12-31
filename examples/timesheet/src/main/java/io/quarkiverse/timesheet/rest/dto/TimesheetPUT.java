package io.quarkiverse.timesheet.rest.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.LocalDate;

public record TimesheetPUT(
        @NotNull @Positive Integer projectId,
        @NotNull LocalDate workDate,
        @NotNull @DecimalMin(value = "0.0") @DecimalMax("8.0") BigDecimal hours
) {
    private static final BigDecimal HALF_HOUR = new BigDecimal("0.5");

    @JsonIgnore
    @AssertTrue(message = "hours must be a whole or half hour, e.g. 2 or 2.5")
    public boolean isWholeOrHalfHours() {
        return hours == null || hours.remainder(HALF_HOUR).signum() == 0;
    }
}
