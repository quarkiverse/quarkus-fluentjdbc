package io.quarkiverse.fluentjdbc.runtime;

import java.util.Locale;
import java.util.function.Function;

import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Produces;
import jakarta.enterprise.inject.Reserve;
import jakarta.inject.Singleton;

import org.codejargon.fluentjdbc.api.mapper.ObjectMappers;

/**
 * Provides the default {@link ObjectMappers}. An application can replace it with its own producer.
 */
public class ObjectMappersProducer {

    @Produces
    @Reserve
    @Priority(0)
    @Singleton
    ObjectMappers objectMappers(FluentJdbcConfig config) {
        var ignored = config.objectMappers().ignoredCharacters();
        Function<String, String> converter = name -> {
            var matchable = new StringBuilder(name.length());
            name.toLowerCase(Locale.ROOT).chars()
                    .filter(c -> ignored.indexOf(c) < 0)
                    .forEach(matchable::appendCodePoint);
            return matchable.toString();
        };
        return ObjectMappers.builder().fieldNameConverter(converter).build();
    }
}
