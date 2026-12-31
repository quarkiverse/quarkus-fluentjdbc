package io.quarkiverse.timesheet.rest.dto;

import java.math.BigDecimal;

public record ProjectHours(String projectCode, String projectName, BigDecimal totalHours) {
}
