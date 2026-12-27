package io.quarkiverse.petstore.repository.model;

import com.fasterxml.jackson.annotation.JsonAlias;

import java.time.LocalDate;

public record Visit(Long id, Long petId, @JsonAlias("visit_date") LocalDate visitDate, String description) {
}
