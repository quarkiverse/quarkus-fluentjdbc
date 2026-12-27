package io.quarkiverse.petstore.rest.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.PastOrPresent;
import org.hibernate.validator.constraints.Length;

import java.time.LocalDate;

public record PetPUT(
        @Length(min = 3, max = 30, message = "Name must be between 3 and 30 characters long")
        String name,

        @PastOrPresent(message = "Birth date must be in the past or present")
        LocalDate birthDate,

        PetType type
) {

    @JsonIgnore
    @AssertTrue(message = "At least one field must be provided for update")
    public boolean isValid() {
        return name != null || birthDate != null || type != null;
    }

    public enum PetType {
        DOG,
        CAT,
        LIZARD,
        SNAKE,
        BIRD,
        HAMSTER
    }
}
