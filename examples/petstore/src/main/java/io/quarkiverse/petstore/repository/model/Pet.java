package io.quarkiverse.petstore.repository.model;

import java.time.LocalDate;


public record Pet(int id, String name, LocalDate birthDate, int typeId, int ownerId) {
}
