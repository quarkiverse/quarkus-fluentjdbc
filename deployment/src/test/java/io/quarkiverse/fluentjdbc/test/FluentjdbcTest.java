package io.quarkiverse.fluentjdbc.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.Optional;
import java.util.UUID;

import jakarta.inject.Inject;

import org.codejargon.fluentjdbc.api.FluentJdbc;
import org.codejargon.fluentjdbc.api.mapper.Mappers;
import org.codejargon.fluentjdbc.api.mapper.ObjectMappers;
import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.quarkiverse.fluentjdbc.runtime.FluentJdbcConfig;
import io.quarkiverse.fluentjdbc.runtime.repository.DynamicQuery;
import io.quarkus.test.QuarkusExtensionTest;

public class FluentjdbcTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(Fruit.class, FruitRaw.class, SearchCriteria.class)
                    .addAsResource("application.properties"));

    @Inject
    FluentJdbc jdbc;

    @Inject
    FluentJdbcConfig config;

    @Inject
    ObjectMappers objectMappers;

    @BeforeEach
    public void cleanUp() {
        this.jdbc.query().plainConnection(con -> {
            try (var stmt = con.createStatement()) {
                return stmt.execute("""
                            CREATE TABLE IF NOT EXISTS fruit (
                                id SERIAL PRIMARY KEY,
                                ext_id UUID NOT NULL,
                                name VARCHAR(255) NOT NULL,
                                type VARCHAR(255) NOT NULL
                            )
                        """);
            }
        });
        this.jdbc.query()
                .transaction()
                .inNoResult(() -> {
                    this.jdbc.query().update("delete from fruit").run();
                    this.jdbc.query()
                            .update("insert into fruit(ext_id, name, type) values(?,?,?)")
                            .params(UUID.randomUUID(), "McIntosh", "apple")
                            .run();
                });

        var count = this.jdbc.query().select("select count(*) from fruit").singleResult(Mappers.singleLong());
        assertEquals(1L, count);
    }

    @Test
    @Order(1)
    void notNull() {
        assertNotNull(this.jdbc);
        assertNotNull(this.config);

        assertEquals(100, this.config.batchSize());
        assertEquals(50, this.config.fetchSize());
        assertEquals(Optional.empty(), this.config.transactionIsolation());
        assertEquals("_", this.config.objectMappers().ignoredCharacters());
    }

    @Test
    @Order(2)
    void mapsRecordsFromTable() {
        var fruit = this.jdbc.query()
                .select("select * from fruit")
                .singleResult(this.objectMappers.forClass(Fruit.class));

        assertEquals("McIntosh", fruit.name());
        assertEquals("apple", fruit.type());
        assertNotNull(fruit.extId());

        var raw = this.jdbc.query()
                .select("select * from fruit")
                .singleResult(this.objectMappers.forClass(FruitRaw.class));

        assertEquals(fruit.extId(), raw.ext_id());
    }

    @ParameterizedTest
    @CsvSource(textBlock = """
            ,,1
            mcIntosh,,1
            ,apple,1
            ,Apple,0
            ,peer,0
            """)
    void dynamicSearch(String name, String type, int expectedCount) {
        var queryResult = new DynamicQuery()
                .selectClauses("lower(name) like lower(:name)", "type")
                .params(name, type)
                .withWhere()
                .build();

        var fruits = this.jdbc.query()
                .select("select * from fruit %s order by id".formatted(queryResult.query()))
                .params(queryResult.parameters())
                .listResult(this.objectMappers.forClass(Fruit.class));

        assertEquals(expectedCount, fruits.size());
    }

    @Test
    void dynamicSearchWithDto() {
        var queryResult = new DynamicQuery()
                .selectClauses("lower(name) like lower(:name)", "type")
                .paramsFromDto(new SearchCriteria("mcIntosh", null))
                .withWhere()
                .build();

        var fruits = this.jdbc.query()
                .select("select * from fruit %s order by id".formatted(queryResult.query()))
                .params(queryResult.parameters())
                .listResult(this.objectMappers.forClass(Fruit.class));

        assertEquals(1, fruits.size());
    }

    public record Fruit(UUID extId, String name, String type) {
    }

    public record FruitRaw(UUID ext_id, String name, String type) {
    }

    public record SearchCriteria(String name, String type) {
    }
}
