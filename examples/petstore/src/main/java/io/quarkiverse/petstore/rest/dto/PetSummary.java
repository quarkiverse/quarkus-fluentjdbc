package io.quarkiverse.petstore.rest.dto;

import java.time.LocalDate;

public record PetSummary(String name, LocalDate birthDate) {

    // used by Jackson to show the age (calculated field)
    public int getAge() {
        return LocalDate.now().getYear() - this.birthDate.getYear();
    }
}
