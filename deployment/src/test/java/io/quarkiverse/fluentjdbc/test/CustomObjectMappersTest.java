package io.quarkiverse.fluentjdbc.test;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.codejargon.fluentjdbc.api.FluentJdbc;
import org.codejargon.fluentjdbc.api.mapper.ObjectMapperRsExtractor;
import org.codejargon.fluentjdbc.api.mapper.ObjectMappers;
import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.fluentjdbc.runtime.repository.FluentRepository;
import io.quarkiverse.fluentjdbc.runtime.repository.Sort;
import io.quarkus.test.QuarkusExtensionTest;

class CustomObjectMappersTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(Values.class, Producer.class, Repository.class, Label.class)
                    .addAsResource("application.properties"));

    @Inject
    FluentJdbc jdbc;

    @Inject
    ObjectMappers objectMappers;

    @Inject
    Repository repository;

    @Test
    void usesCustomExtractorFromUserProducer() {
        var id = UUID.randomUUID();
        var values = this.jdbc.query()
                .select("select ?::uuid as id, 'x' as name")
                .params(id.toString())
                .singleResult(this.objectMappers.forClass(Values.class));

        assertEquals(new Values(id, "x"), values);
    }

    @Test
    void projectionUsesCustomNameConverterToSelectEntityColumn() {
        this.jdbc.query().update("drop table if exists custom_projection").run();
        this.jdbc.query().update("create table custom_projection (id uuid primary key, name varchar(50))").run();
        var id = UUID.randomUUID();
        this.jdbc.query().update("insert into custom_projection (id, name) values (?::uuid, ?)")
                .params(id.toString(), "apple").run();
        assertEquals(new Label("apple"), this.repository.findById(id, Label.class).orElseThrow());
    }

    @Test
    void projectedKeysetUsesCustomExtractorForCursor() {
        this.jdbc.query().update("drop table if exists custom_projection").run();
        this.jdbc.query().update("create table custom_projection (id uuid primary key, name varchar(50))").run();
        var firstId = UUID.fromString("00000000-0000-0000-0000-000000000001");
        var secondId = UUID.fromString("00000000-0000-0000-0000-000000000002");
        this.jdbc.query().update("insert into custom_projection (id, name) values (?::uuid, ?), (?::uuid, ?)")
                .params(firstId.toString(), "apple", secondId.toString(), "pear").run();
        var first = this.repository.findAllKeyset(Sort.by("id"), 1, Label.class);
        assertEquals(new Label("apple"), first.items().getFirst());
        assertEquals(Map.of("id", firstId), first.nextKey());
        var second = this.repository.findAllKeyset(Sort.by("id"), first.nextKey(), 1, Label.class);
        assertEquals(new Label("pear"), second.items().getFirst());
    }

    @ApplicationScoped
    public static class Producer {

        @Produces
        @Singleton
        ObjectMappers objectMappers() {
            return ObjectMappers.builder()
                    .fieldNameConverter(name -> name.equalsIgnoreCase("label") ? "name" : name.toLowerCase(Locale.ROOT))
                    .extractors(Map.of(UUID.class,
                            (ObjectMapperRsExtractor<UUID>) (rs, i) -> rs.getObject(i, UUID.class)))
                    .build();
        }
    }

    public record Values(UUID id, String name) {
    }

    public record Label(String label) {
    }

    @ApplicationScoped
    public static class Repository extends FluentRepository<Values, UUID> {
        public Repository() {
            super("custom_projection", "id");
        }
    }
}
