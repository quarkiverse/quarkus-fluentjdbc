package io.quarkiverse.fluentjdbc.runtime;

import java.sql.SQLException;

import javax.sql.DataSource;

import org.codejargon.fluentjdbc.api.query.SelectQuery;

import io.quarkus.logging.Log;

enum PagingDialect {
    LIMIT_OFFSET,
    OFFSET_FETCH,
    FALLBACK;

    static PagingDialect detect(DataSource dataSource) {
        try (var connection = dataSource.getConnection()) {
            var metadata = connection.getMetaData();
            var product = metadata.getDatabaseProductName();
            var version = metadata.getDatabaseMajorVersion();
            var dialect = forDatabase(product, version);
            if (dialect == FALLBACK) {
                Log.warnf("SQL pagination is not supported for %s %d; falling back to JDBC pagination", product, version);
            }
            return dialect;
        } catch (SQLException e) {
            throw new IllegalStateException("Could not determine the database pagination dialect", e);
        }
    }

    static PagingDialect forDatabase(String product, int majorVersion) {
        return switch (product) {
            case "PostgreSQL", "MySQL", "MariaDB", "SQLite", "H2" -> LIMIT_OFFSET;
            case "Oracle" -> majorVersion >= 12 ? OFFSET_FETCH : FALLBACK;
            case "Microsoft SQL Server" -> majorVersion >= 11 ? OFFSET_FETCH : FALLBACK;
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
