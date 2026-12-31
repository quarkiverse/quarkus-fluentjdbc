package io.quarkiverse.flightbooking;

import io.quarkus.arc.Unremovable;
import io.quarkus.logging.Log;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.codejargon.fluentjdbc.api.FluentJdbc;
import org.codejargon.fluentjdbc.api.query.listen.AfterQueryListener;

import static java.nio.charset.StandardCharsets.UTF_8;

public class App {

    @Inject
    FluentJdbc jdbc;

    // run import.sql on startup
    public void start(@Observes StartupEvent event) {
        this.jdbc.query()
                .transaction()
                .inNoResult(() -> this.jdbc.query().plainConnection(con -> {
                    try (var statement = con.createStatement()) {
                        statement.execute(importScript());
                        Log.info("Import script executed successfully");
                    }
                    return null;
                }));
    }

    @Produces
    @Singleton
    @Unremovable
    static AfterQueryListener queryListener() {
        return execution -> {
            if (execution.success()) {
                Log.debugf("\n[%s] - %d ms", execution.sql(), execution.executionTimeMs());
            }
        };
    }

    private String importScript() {
        try (var sql = this.getClass().getResourceAsStream("/import.sql")) {
            if (sql == null) {
                throw new IllegalStateException("Could not find import.sql");
            }
            return new String(sql.readAllBytes(), UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to read import.sql", e);
        }
    }
}
