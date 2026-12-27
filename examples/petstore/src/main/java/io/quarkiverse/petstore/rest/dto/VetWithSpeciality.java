package io.quarkiverse.petstore.rest.dto;

import io.vertx.core.json.Json;
import jakarta.ws.rs.WebApplicationException;

import java.sql.ResultSet;
import java.sql.SQLException;

public record VetWithSpeciality(Integer id, String firstName, String lastName, String[] specialties) {

    public static VetWithSpeciality fromRow(ResultSet resultSet) {
        try {
            var specialties = resultSet.getString("specialties");
            return new VetWithSpeciality(
                    resultSet.getInt("id"),
                    resultSet.getString("first_name"),
                    resultSet.getString("last_name"),
                    specialties != null ? Json.decodeValue(specialties, String[].class) : null
            );
        } catch (SQLException e) {
            throw new WebApplicationException(e, 500);
        }
    }
}
