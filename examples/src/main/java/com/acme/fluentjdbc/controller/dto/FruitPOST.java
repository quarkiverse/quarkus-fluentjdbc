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
    public FruitPOST(String name, String type, BigDecimal calories, BigDecimal carbohydrates, BigDecimal fiber, BigDecimal sugars, BigDecimal fat, BigDecimal protein) {
        this.name = name.toLowerCase(Locale.ROOT);
        this.type = type.toLowerCase(Locale.ROOT);
        this.calories = Objects.requireNonNullElse(calories, ZERO);
        this.carbohydrates = Objects.requireNonNullElse(carbohydrates, ZERO);
        this.fiber = Objects.requireNonNullElse(fiber, ZERO);
        this.sugars = Objects.requireNonNullElse(sugars, ZERO);
        this.fat = Objects.requireNonNullElse(fat, ZERO);
        this.protein = Objects.requireNonNullElse(protein, ZERO);
    }
}
