package io.quarkiverse.fluentjdbc.runtime;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;
import java.util.Optional;

import org.codejargon.fluentjdbc.api.mapper.ObjectMapperRsExtractor;

/**
 * Reads the values for the generated mappers, with the same rules as the reflective mapper of FluentJdbc: the extractor
 * for the type of the field, otherwise {@link ResultSet#getObject(int)}, and {@code null} for an SQL NULL unless the field
 * is primitive.
 */
@SuppressWarnings("rawtypes")
public final class MapperSupport {

    private MapperSupport() {
    }

    /**
     * @param column the 1-based column index, 0 if there is no column for the field
     * @return the value, or the default value of the type if there is no column or the value is null and the type is primitive
     */
    public static Object read(ResultSet rs, int column, Class<?> type, Map<Class, ObjectMapperRsExtractor> extractors)
            throws SQLException {
        if (column == 0) {
            return defaultValue(type);
        }
        var extractor = extractors.get(type);
        var value = extractor != null ? extractor.extract(rs, column) : rs.getObject(column);
        if (type.isPrimitive()) {
            return value != null ? value : defaultValue(type);
        }
        return rs.wasNull() ? null : value;
    }

    /**
     * @param column the 1-based column index, 0 if there is no column for the field
     * @param type the type argument of the {@code Optional}
     */
    public static Optional<?> readOptional(ResultSet rs, int column, Class<?> type,
            Map<Class, ObjectMapperRsExtractor> extractors) throws SQLException {
        var value = read(rs, column, type, extractors);
        if (value != null && !type.isInstance(value)) {
            throw new IllegalStateException(
                    "Can't map value of class %s to Optional<%s>".formatted(value.getClass().getName(), type.getName()));
        }
        return Optional.ofNullable(value);
    }

    private static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive()) {
            return null;
        }
        return switch (type.getName()) {
            case "boolean" -> Boolean.FALSE;
            case "byte" -> (byte) 0;
            case "short" -> (short) 0;
            case "char" -> (char) 0;
            case "int" -> 0;
            case "long" -> 0L;
            case "float" -> 0f;
            default -> 0d;
        };
    }
}
