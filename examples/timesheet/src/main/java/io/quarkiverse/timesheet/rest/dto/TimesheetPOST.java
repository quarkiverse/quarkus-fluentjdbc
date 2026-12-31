package io.quarkiverse.timesheet.rest.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record TimesheetPOST(
        @NotNull @Positive Integer userId,
        @NotNull @Positive Integer projectId,
        @NotNull LocalDate workDate,
        @NotNull @DecimalMin(value = "0.0", inclusive = false) @DecimalMax("8.0") BigDecimal hours,
        @Size(max = 255) String description) {

    private static final BigDecimal HALF_HOUR = new BigDecimal("0.5");

    @JsonIgnore
    @AssertTrue(message = "hours must be a whole or half hour, e.g. 2 or 2.5")
    public boolean isWholeOrHalfHours() {
        return hours == null || hours.remainder(HALF_HOUR).signum() == 0;
    }
}
