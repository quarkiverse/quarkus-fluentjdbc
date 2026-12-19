package io.quarkiverse.fluentjdbc.test;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.codejargon.fluentjdbc.api.mapper.ObjectMappers;
import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

class FinalMapperFieldTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class).addClasses(Child.class, Parent.class))
            .assertException(error -> {
                var cause = error;
                while (cause.getCause() != null) {
                    cause = cause.getCause();
                }
                assertTrue(cause.getMessage().contains("final field"), cause.toString());
                assertTrue(cause.getMessage().contains("constant"), cause.toString());
            });

    @Test
    void rejectsInheritedFinalField() {
    }

    void usage(ObjectMappers objectMappers) {
        objectMappers.forClass(Child.class);
    }

    public static class Parent {
        private final String constant = "original";
    }

    public static class Child extends Parent {
    }
}
