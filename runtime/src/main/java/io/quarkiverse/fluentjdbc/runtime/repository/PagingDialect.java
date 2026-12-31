package io.quarkiverse.fluentjdbc.runtime.repository;

import org.codejargon.fluentjdbc.api.query.SelectQuery;
import org.eclipse.microprofile.config.ConfigProvider;

import io.quarkus.logging.Log;

enum PagingDialect {
    LIMIT_OFFSET,
    OFFSET_FETCH,
    FALLBACK;

    static PagingDialect detect() {
        var dbKind = ConfigProvider.getConfig()
                .getOptionalValue("quarkus.datasource.db-kind", String.class)
                .orElse("unknown");
        var dialect = forDatabaseKind(dbKind);
        if (dialect == FALLBACK) {
            Log.warnf("SQL pagination is not supported for datasource db-kind %s; falling back to JDBC pagination", dbKind);
        }
        return dialect;
    }

    static PagingDialect forDatabaseKind(String dbKind) {
        return switch (dbKind) {
            case "postgresql", "mysql", "mariadb", "sqlite", "h2" -> LIMIT_OFFSET;
            case "oracle", "mssql" -> OFFSET_FETCH;
            default -> FALLBACK;
        };
    }

    String sql(String sql) {
        return switch (this) {
            case LIMIT_OFFSET -> sql + " limit ? offset ?";
            case OFFSET_FETCH -> sql + " offset ? rows fetch next ? rows only";
            case FALLBACK -> sql;
        };
    }

    SelectQuery parameters(SelectQuery query, Page page) {
        return switch (this) {
            case LIMIT_OFFSET -> query.params((long) page.size() + 1, page.offset());
            case OFFSET_FETCH -> query.params(page.offset(), (long) page.size() + 1);
            case FALLBACK -> query;
        };
    }
}
