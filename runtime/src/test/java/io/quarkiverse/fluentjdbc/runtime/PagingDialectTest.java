package io.quarkiverse.fluentjdbc.runtime;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.reflect.Proxy;

import org.codejargon.fluentjdbc.api.query.SelectQuery;
import org.junit.jupiter.api.Test;

class PagingDialectTest {

    @Test
    void selectsDialectForSupportedDatabasesAndVersions() {
        for (var product : new String[] { "PostgreSQL", "MySQL", "MariaDB", "SQLite", "H2" }) {
            assertEquals(PagingDialect.LIMIT_OFFSET, PagingDialect.forDatabase(product, 1));
        }
        assertEquals(PagingDialect.OFFSET_FETCH, PagingDialect.forDatabase("Oracle", 12));
        assertEquals(PagingDialect.FALLBACK, PagingDialect.forDatabase("Oracle", 11));
        assertEquals(PagingDialect.OFFSET_FETCH, PagingDialect.forDatabase("Microsoft SQL Server", 11));
        assertEquals(PagingDialect.FALLBACK, PagingDialect.forDatabase("Microsoft SQL Server", 10));
        assertEquals(PagingDialect.FALLBACK, PagingDialect.forDatabase("unknown", 1));
    }

    @Test
    void rendersSqlAndBindsParametersInDialectOrder() {
        var bound = new Object[1][];
        var query = (SelectQuery) Proxy.newProxyInstance(SelectQuery.class.getClassLoader(),
                new Class<?>[] { SelectQuery.class }, (proxy, method, args) -> {
                    if (method.getName().equals("params")) {
                        bound[0] = (Object[]) args[0];
                    }
                    return proxy;
                });
        var page = Page.of(3, 10);

        assertEquals("select id from item order by id limit ? offset ?",
                PagingDialect.LIMIT_OFFSET.sql("select id from item order by id"));
        PagingDialect.LIMIT_OFFSET.parameters(query, page);
        assertArrayEquals(new Object[] { 11L, 30L }, bound[0]);

        assertEquals("select id from item order by id offset ? rows fetch next ? rows only",
                PagingDialect.OFFSET_FETCH.sql("select id from item order by id"));
        PagingDialect.OFFSET_FETCH.parameters(query, page);
        assertArrayEquals(new Object[] { 30L, 11L }, bound[0]);

        bound[0] = null;
        assertEquals("select id from item", PagingDialect.FALLBACK.sql("select id from item"));
        PagingDialect.FALLBACK.parameters(query, page);
        assertNull(bound[0]);

        PagingDialect.LIMIT_OFFSET.parameters(query, Page.of(1, Integer.MAX_VALUE));
        assertArrayEquals(new Object[] { 2147483648L, 2147483647L }, bound[0]);
    }
}
