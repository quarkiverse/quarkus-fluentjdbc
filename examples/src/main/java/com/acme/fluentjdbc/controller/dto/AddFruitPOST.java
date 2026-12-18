package com.acme.fluentjdbc.controller.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record AddFruitPOST(@NotNull @Min(1) Long farmerId, @NotNull UUID fruitId, @NotNull @Min(1) Integer amount) {
}
