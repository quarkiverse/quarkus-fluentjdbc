package io.quarkiverse.fluentjdbc.runtime;

import java.util.Map;
import java.util.function.Function;

import org.codejargon.fluentjdbc.api.mapper.ObjectMapperRsExtractor;
import org.codejargon.fluentjdbc.api.query.Mapper;

/**
 * The body of {@code ObjectMappers.forClass(Class)} of FluentJdbc, which the extension replaces at build time:
 * the class is mapped by the mapper that was generated for it, instead of with reflection.
 */
public final class GeneratedMappers {

    private GeneratedMappers() {
    }

    /**
     * @param mappers the mapper cache of the calling {@code ObjectMappers} instance
     * @param extractors the extractors of the calling {@code ObjectMappers} instance
     * @param converter the field name converter of the calling {@code ObjectMappers} instance
     */
    @SuppressWarnings({ "unchecked", "rawtypes" })
    public static Mapper<?> forClass(Map<Class, Mapper<?>> mappers, Map<Class, ObjectMapperRsExtractor> extractors,
            Function<String, String> converter, Class<?> type) {
        return mappers.computeIfAbsent(type, t -> new GeneratedObjectMapper(MapperRegistry.find(t), extractors, converter));
    }
}
