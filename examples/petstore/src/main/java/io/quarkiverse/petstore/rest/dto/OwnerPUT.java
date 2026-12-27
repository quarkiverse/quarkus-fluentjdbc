package io.quarkiverse.petstore.rest.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import org.hibernate.validator.constraints.Length;

public record OwnerPUT(

        @NotBlank
        @Length(min = 3, max = 30)
        String firstName,

        @NotBlank
        @Length(min = 3, max = 30)
        String lastName,

        @NotBlank
        @Length(min = 3, max = 255)
        String address,

        @NotBlank
        @Length(min = 3, max = 80)
        String city,

        @NotBlank
        @Digits(fraction = 0, integer = 10)
        String telephone
) {
}
