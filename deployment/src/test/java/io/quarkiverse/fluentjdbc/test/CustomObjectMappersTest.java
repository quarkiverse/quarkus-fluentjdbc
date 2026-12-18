package io.quarkiverse.fluentjdbc.test;

import static org.junit.jupiter.api.Assertions.assertEquals;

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

import io.quarkus.test.QuarkusExtensionTest;

class CustomObjectMappersTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(Values.class, Producer.class)
                    .addAsResource("application.properties"));

    @Inject
    FluentJdbc jdbc;

    @Inject
    ObjectMappers objectMappers;

    @Test
    void usesCustomExtractorFromUserProducer() {
        var id = UUID.randomUUID();
        var values = this.jdbc.query()
                .select("select ?::uuid as id, 'x' as name")
                .params(id.toString())
                .singleResult(this.objectMappers.forClass(Values.class));

        assertEquals(new Values(id, "x"), values);
    }

    @ApplicationScoped
    public static class Producer {

        @Produces
        @Singleton
        ObjectMappers objectMappers() {
            return ObjectMappers.builder()
                    .extractors(Map.of(UUID.class,
                            (ObjectMapperRsExtractor<UUID>) (rs, i) -> rs.getObject(i, UUID.class)))
                    .build();
        }
    }

    public record Values(UUID id, String name) {
    }
}
