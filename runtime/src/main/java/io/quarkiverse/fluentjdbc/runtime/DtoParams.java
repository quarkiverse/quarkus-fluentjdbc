package io.quarkiverse.fluentjdbc.runtime;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import io.vertx.core.json.JsonObject;

/**
 * Converts a DTO to query parameters, without reflection: the reader that was generated at build time for the static type of
 * the argument passed to a {@link DtoParam} parameter reads a record or a class, and a {@link Map} or a {@link JsonObject} is
 * copied as it is.
 */
public final class DtoParams {

    private DtoParams() {
    }

    /**
     * Reads all fields of the DTO, for use with {@code namedParams(...)} of a query such as
     * {@code insert into fruit(id, name) values(:id, :name)}. Enums are given by name and an {@link Optional} by its content.
     *
     * @param dto a record or a class that is declared with its concrete type at the call site, a {@link Map} (its keys are the
     *        names) or a {@link JsonObject}
     * @return a modifiable map with the field names in declaration order (superclass fields first), so that extra parameters
     *         such as a generated id can be added
     * @throws IllegalArgumentException when no reader was generated for the class of the DTO
     */
    @SuppressWarnings({ "unchecked", "rawtypes" })
    public static Map<String, Object> toMap(@DtoParam Object dto) {
        var result = new LinkedHashMap<String, Object>();
        if (dto instanceof JsonObject json) {
            result.putAll(json.getMap());
            return result;
        }
        if (dto instanceof Map<?, ?> map) {
            map.forEach((key, value) -> result.put(String.valueOf(key), value));
            return result;
        }
        var entry = DtoReaderRegistry.entry(dto.getClass());
        if (entry == null) {
            throw new IllegalArgumentException(
                    "No reader was generated for %s: pass it as a record or class with its concrete type, a Map or a JsonObject"
                            .formatted(dto.getClass().getName()));
        }
        GeneratedDtoReader reader = entry.reader();
        String[] names = entry.names();
        Object[] values = reader.values(dto);
        for (int i = 0; i < names.length; i++) {
            result.put(names[i], toParameter(values[i]));
        }
        return result;
    }

    /**
     * Converts a value that was read by a generated reader: enums by name, an {@link Optional} by its content.
     */
    public static Object toParameter(Object value) {
        if (value instanceof Optional<?> optional) {
            return toParameter(optional.orElse(null));
        }
        if (value instanceof Enum<?> enumValue) {
            return enumValue.name();
        }
        return value;
    }
}
