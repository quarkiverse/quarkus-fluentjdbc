package io.quarkiverse.petstore.rest.dto;

import io.quarkiverse.petstore.repository.model.Visit;
import io.vertx.core.json.Json;
import jakarta.ws.rs.WebApplicationException;

import java.sql.ResultSet;
import java.sql.SQLException;

public record PetWithVisits(int id, String name, String birthDate, String type, Visit[] visits) {

    public static PetWithVisits fromRow(ResultSet row) {
        try {
            var visits = row.getString("visit_dates");
            return new PetWithVisits(
                    row.getInt("id"),
                    row.getString("name"),
                    row.getString("birth_date"),
                    row.getString("type"),
                    visits == null ? null : Json.decodeValue(visits, Visit[].class)
            );
        } catch (SQLException e) {
            throw new WebApplicationException(e, 500);
        }
    }
}
