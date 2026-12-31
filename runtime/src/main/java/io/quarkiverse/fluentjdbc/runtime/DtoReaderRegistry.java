package io.quarkiverse.fluentjdbc.runtime;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Holds the DTO readers installed during Quarkus static initialization.
 */
public final class DtoReaderRegistry {

    private static final ConcurrentHashMap<Class<?>, Entry> READERS = new ConcurrentHashMap<>();

    record Entry(GeneratedDtoReader<?> reader, String[] names) {
    }

    private DtoReaderRegistry() {
    }

    /**
     * @return the generated reader of the type, or {@code null} when the type was not seen at build time
     */
    @SuppressWarnings("unchecked")
    public static <T> GeneratedDtoReader<T> find(Class<T> type) {
        var entry = READERS.get(type);
        return entry == null ? null : (GeneratedDtoReader<T>) entry.reader();
    }

    static Entry entry(Class<?> type) {
        return READERS.get(type);
    }

    public static void register(Class<?> type, GeneratedDtoReader<?> reader) {
        READERS.put(type, new Entry(reader, reader.fieldNames().clone()));
    }

    public static void unregister(Class<?> type, GeneratedDtoReader<?> reader) {
        READERS.computeIfPresent(type, (key, entry) -> entry.reader() == reader ? null : entry);
    }
}
