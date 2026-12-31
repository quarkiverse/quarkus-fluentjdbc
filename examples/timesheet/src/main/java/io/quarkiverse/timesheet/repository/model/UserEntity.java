package io.quarkiverse.timesheet.repository.model;

import com.fasterxml.jackson.annotation.JsonAlias;

public record UserEntity(Integer id, @JsonAlias("first_name") String firstName, @JsonAlias("last_name") String lastName, String email) {
}
