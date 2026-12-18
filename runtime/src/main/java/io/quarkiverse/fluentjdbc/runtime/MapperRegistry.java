package io.quarkiverse.fluentjdbc.runtime;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Holds the mappers installed during Quarkus static initialization.
 */
public final class MapperRegistry {

    private static final ConcurrentHashMap<Class<?>, GeneratedMapper<?>> MAPPERS = new ConcurrentHashMap<>();

    private MapperRegistry() {
    }

    public static GeneratedMapper<?> find(Class<?> type) {
        var mapper = MAPPERS.get(type);
        if (mapper == null) {
            throw new IllegalArgumentException("No generated mapper for " + type.getName()
                    + ". Create it with objectMappers.forClass(" + type.getSimpleName() + ".class) in application code"
                    + " (the class must be a class literal) and only after Quarkus has started.");
        }
        return mapper;
    }

    static void register(Class<?> type, GeneratedMapper<?> mapper) {
        MAPPERS.put(type, mapper);
    }

    static void unregister(Class<?> type, GeneratedMapper<?> mapper) {
        MAPPERS.remove(type, mapper);
    }
}
