package io.quarkiverse.fluentjdbc.test;

import static org.junit.jupiter.api.Assertions.assertEquals;

import jakarta.inject.Inject;

import org.codejargon.fluentjdbc.api.FluentJdbc;
import org.codejargon.fluentjdbc.api.mapper.ObjectMappers;
import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

class IgnoredCharactersTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClass(Fruit.class)
                    .addAsResource("application.properties"))
            .overrideConfigKey("quarkus.fluentjdbc.object-mappers.ignored-characters", "-");

    @Inject
    FluentJdbc jdbc;

    @Inject
    ObjectMappers objectMappers;

    @Test
    void usesConfiguredIgnoredCharacters() {
        var fruit = this.jdbc.query()
                .select("select 'apple' as name, 'sweet' as \"fruit-type\"")
                .singleResult(this.objectMappers.forClass(Fruit.class));

        assertEquals(new Fruit("apple", "sweet"), fruit);
    }

    public record Fruit(String name, String fruitType) {
    }
}
