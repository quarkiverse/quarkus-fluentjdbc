package io.quarkiverse.fluentjdbc.test;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.codejargon.fluentjdbc.api.mapper.ObjectMappers;
import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

class NoDefaultConstructorTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class).addClass(NoDefault.class))
            .assertException(error -> {
                var cause = error;
                while (cause.getCause() != null) {
                    cause = cause.getCause();
                }
                assertTrue(cause.getMessage().contains("no-arg constructor"), cause.toString());
            });

    @Test
    void rejectsClassWithoutNoArgConstructor() {
    }

    // only scanned at build time, never called
    void usage(ObjectMappers objectMappers) {
        objectMappers.forClass(NoDefault.class);
    }

    public static class NoDefault {
        String name;

        public NoDefault(String name) {
            this.name = name;
        }
    }
}
