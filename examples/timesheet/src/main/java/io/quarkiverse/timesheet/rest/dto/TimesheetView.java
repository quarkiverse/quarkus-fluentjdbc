package io.quarkiverse.timesheet.rest.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * A timesheet row joined with its project, the result of a custom query.
 */
public record TimesheetView(Integer id, LocalDate workDate, Integer projectId, String projectName, BigDecimal hours, String description) {
}
