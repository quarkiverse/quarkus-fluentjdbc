package io.quarkiverse.petstore.rest.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.jboss.resteasy.reactive.RestQuery;

import java.time.LocalDate;

public record SearchCriteria(
        @RestQuery String name,
        @RestQuery LocalDate birthDate,
        @RestQuery @Min(1) @Max(100) Integer maxAge
) {
}
