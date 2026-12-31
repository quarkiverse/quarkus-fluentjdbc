package io.quarkiverse.fluentjdbc.runtime.repository;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import io.quarkiverse.fluentjdbc.runtime.DtoReaderRegistry;
import io.quarkiverse.fluentjdbc.runtime.GeneratedDtoReader;

/**
 * What a repository knows of its entity, read through the generated reader, and the naming rules between properties,
 * columns and SQL.
 */
final class EntityMetadata<T> {

    private static final Pattern SQL_NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)*");

    final Class<T> entity;
    final GeneratedDtoReader<T> reader;
    final Map<String, String> columns = new LinkedHashMap<>();
    final String idProperty;
    final int idIndex;
    final String columnList;

    EntityMetadata(Class<T> entity, String idColumn) {
        this.entity = entity;
        this.reader = DtoReaderRegistry.find(entity);
        if (reader == null) {
            throw new IllegalStateException(
                    "No reader was generated for %s, is it a record or a class with a default constructor?"
                            .formatted(entity.getName()));
        }
        String found = null;
        int foundIndex = -1;
        var names = reader.fieldNames();
        for (int i = 0; i < names.length; i++) {
            var name = names[i];
            var column = toColumn(name);
            columns.put(name, column);
            if (column.toLowerCase(Locale.ROOT).equals(idColumn.toLowerCase(Locale.ROOT))) {
                found = name;
                foundIndex = i;
            }
        }
        if (found == null) {
            throw new IllegalStateException("%s has no field for the id column %s".formatted(entity.getName(), idColumn));
        }
        this.idProperty = found;
        this.idIndex = foundIndex;
        this.columnList = String.join(", ", columns.values());
    }

    String column(String name) {
        return columns.get(property(name));
    }

    /**
     * @param name a property of the entity or one of its columns
     * @return the property
     * @throws IllegalArgumentException when the entity has no such property or column
     */
    String property(String name) {
        if (columns.containsKey(name)) {
            return name;
        }
        for (var entry : columns.entrySet()) {
            if (entry.getValue().equals(name)) {
                return entry.getKey();
            }
        }
        throw new IllegalArgumentException("unknown property or column %s of %s".formatted(name, entity.getSimpleName()));
    }

    Map<String, Object> values(T row) {
        var names = reader.fieldNames();
        var values = reader.values(row);
        var result = new LinkedHashMap<String, Object>();
        for (int i = 0; i < names.length; i++) {
            result.put(names[i], values[i]);
        }
        return result;
    }

    /**
     * @return the {@code order by} clause with a leading space, or an empty string for an unsorted order
     */
    String orderBy(Sort sort) {
        if (!sort.isSorted()) {
            return "";
        }
        var parts = new ArrayList<String>();
        for (var o : sort.orders()) {
            parts.add("%s %s".formatted(column(o.property()), o.ascending() ? "asc" : "desc"));
        }
        return " order by %s".formatted(String.join(", ", parts));
    }

    static String toColumn(String property) {
        var result = new StringBuilder(property.length() + 4);
        for (int i = 0; i < property.length(); i++) {
            char c = property.charAt(i);
            if (Character.isUpperCase(c) && i > 0 && property.charAt(i - 1) != '_') {
                result.append('_');
            }
            result.append(Character.toLowerCase(c));
        }
        return result.toString();
    }

    /**
     * The inverse of {@link #toColumn(String)}, for a column that is not a property of the entity.
     */
    static String toProperty(String column) {
        var result = new StringBuilder(column.length());
        var upper = false;
        for (int i = 0; i < column.length(); i++) {
            char c = column.charAt(i);
            if (c == '_' && i > 0) {
                upper = true;
            } else {
                result.append(upper ? Character.toUpperCase(c) : c);
                upper = false;
            }
        }
        return result.toString();
    }

    static String requireSqlName(String name) {
        if (name == null || !SQL_NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("not a valid table or column name: %s".formatted(name));
        }
        return name;
    }
}
