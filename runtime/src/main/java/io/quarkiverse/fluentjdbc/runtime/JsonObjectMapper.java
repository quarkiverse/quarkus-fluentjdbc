package io.quarkiverse.fluentjdbc.runtime;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.regex.Pattern;

import jakarta.inject.Singleton;

import org.codejargon.fluentjdbc.api.query.Mapper;

import io.vertx.core.json.JsonObject;

@Singleton
public class JsonObjectMapper implements Mapper<JsonObject> {

    static final Pattern UNNAMED_COLUMN = Pattern.compile("\\d+|\\?column\\?");

    @Override
    public JsonObject map(ResultSet rs) throws SQLException {
        var metadata = rs.getMetaData();
        var columnCount = metadata.getColumnCount();
        var result = new JsonObject();

        for (int i = 1; i <= columnCount; i++) {
            result.put(columnName(metadata.getColumnLabel(i), i), rs.getObject(i));
        }
        return result;
    }

    static String columnName(String label, int index) {
        return label == null || label.isBlank() || UNNAMED_COLUMN.matcher(label).matches()
                ? "column_%d".formatted(index)
                : label;
    }
}
