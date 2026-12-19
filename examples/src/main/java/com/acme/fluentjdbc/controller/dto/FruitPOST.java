package com.acme.fluentjdbc.controller.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Objects;

import static java.math.BigDecimal.ZERO;

public record FruitPOST(
        @NotBlank @Size(max = 255) String name,
        @NotBlank @Size(max = 255) String type,
        BigDecimal calories,
        BigDecimal carbohydrates,
        BigDecimal fiber,
        BigDecimal sugars,
        BigDecimal fat,
        BigDecimal protein
) {
    public FruitPOST {
        name = name.toLowerCase(Locale.ROOT);
        type = type.toLowerCase(Locale.ROOT);
        calories = Objects.requireNonNullElse(calories, ZERO);
        carbohydrates = Objects.requireNonNullElse(carbohydrates, ZERO);
        fiber = Objects.requireNonNullElse(fiber, ZERO);
        sugars = Objects.requireNonNullElse(sugars, ZERO);
        fat = Objects.requireNonNullElse(fat, ZERO);
        protein = Objects.requireNonNullElse(protein, ZERO);
    }
}
