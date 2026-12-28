package io.quarkiverse.petstore.rest.dto;

import java.time.LocalDate;

public record PetWithType(String name, LocalDate birthDate, String type) {
}
