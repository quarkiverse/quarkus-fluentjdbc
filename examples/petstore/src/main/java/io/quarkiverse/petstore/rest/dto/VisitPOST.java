package io.quarkiverse.petstore.rest.dto;

import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record VisitPOST(
        @NotBlank @Size(min = 3, max = 30) String petName,
        @NotNull @FutureOrPresent LocalDate visitDate,
        @NotBlank @Size(min = 3, max = 255) String description) {
}
