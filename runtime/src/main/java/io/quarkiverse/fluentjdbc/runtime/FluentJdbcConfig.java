package io.quarkiverse.fluentjdbc.runtime;

import static io.quarkus.runtime.annotations.ConfigPhase.BUILD_AND_RUN_TIME_FIXED;

import java.util.Optional;

import org.codejargon.fluentjdbc.api.query.Transaction.Isolation;

import io.quarkus.runtime.annotations.ConfigRoot;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

@ConfigRoot(phase = BUILD_AND_RUN_TIME_FIXED)
@ConfigMapping(prefix = "quarkus.fluentjdbc")
public interface FluentJdbcConfig {

    /**
     * the default transaction isolation level.
     *
     * @return the default transaction isolation level.
     */
    Optional<Isolation> transactionIsolation();

    /**
     * The default batch size for batch queries.
     * Default is 50.
     *
     * @return default batch size
     */
    @WithDefault("50")
    Integer batchSize();

    /**
     * The default fetch size for queries.
     * Default is 20.
     *
     * @return default fetch size
     */
    @WithDefault("20")
    Integer fetchSize();

    /**
     * The settings of the default {@code ObjectMappers}.
     *
     * @return the object mappers settings
     */
    ObjectMappersConfig objectMappers();

    interface ObjectMappersConfig {

        /**
         * The characters that are ignored when the names of the result set columns are matched with the names of the fields
         * (or record components). The names are also compared case insensitive, so by default {@code email_address}
         * matches the field {@code emailAddress}.
         *
         * @return the characters that are ignored when matching names
         */
        @WithDefault("_")
        String ignoredCharacters();
    }

    default boolean isNotEmpty() {
        return batchSize() != null || fetchSize() != null || transactionIsolation() != null;
    }
}
