package io.quarkiverse.fluentjdbc.runtime;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import org.codejargon.fluentjdbc.api.mapper.ObjectMapperRsExtractor;
import org.codejargon.fluentjdbc.api.query.Mapper;

/**
 * Matches the columns of a result set with the fields of a {@link GeneratedMapper} in the same way as FluentJdbc does:
 * the names of the columns and the fields are both passed through the converter of the {@code ObjectMappers}.
 */
@SuppressWarnings("rawtypes")
public final class GeneratedObjectMapper<T> implements Mapper<T> {

    private static final int MAX_CONVERTED_NAMES = 256;

    private final GeneratedMapper<T> generated;
    private final Map<Class, ObjectMapperRsExtractor> extractors;
    private final Function<String, String> converter;
    private final Map<String, Integer> fieldIndexes = new HashMap<>();
    private final Map<String, String> convertedNames = new ConcurrentHashMap<>();
    private final int fieldCount;

    GeneratedObjectMapper(GeneratedMapper<T> generated, Map<Class, ObjectMapperRsExtractor> extractors,
            Function<String, String> converter) {
        this.generated = generated;
        this.extractors = extractors;
        this.converter = converter;
        var fieldNames = generated.fieldNames();
        this.fieldCount = fieldNames.length;
        for (int i = 0; i < fieldNames.length; i++) {
            this.fieldIndexes.put(convert(fieldNames[i]), i);
        }
    }

    @Override
    public T map(ResultSet rs) throws SQLException {
        var metadata = rs.getMetaData();
        var columns = new int[this.fieldCount];
        for (int column = 1; column <= metadata.getColumnCount(); column++) {
            var field = this.fieldIndexes.get(convert(metadata.getColumnLabel(column)));
            if (field != null) {
                columns[field] = column;
            }
        }
        return this.generated.create(rs, columns, this.extractors);
    }

    public String[] fieldNames() {
        return this.generated.fieldNames();
    }

    public boolean matches(String field, String column) {
        return Objects.equals(convert(field), convert(column));
    }

    public Object[] readFields(ResultSet rs, int[] columns) throws SQLException {
        return this.generated.readFields(rs, columns, this.extractors);
    }

    private String convert(String name) {
        var converted = this.convertedNames.get(name);
        if (converted != null) {
            return converted;
        }
        synchronized (this.convertedNames) {
            converted = this.convertedNames.get(name);
            if (converted != null) {
                return converted;
            }
            converted = this.converter.apply(name);
            if (converted != null && this.convertedNames.size() < MAX_CONVERTED_NAMES) {
                this.convertedNames.put(name, converted);
            }
            return converted;
        }
    }
}
