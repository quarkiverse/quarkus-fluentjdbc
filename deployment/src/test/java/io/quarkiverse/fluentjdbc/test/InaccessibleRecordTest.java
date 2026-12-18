package io.quarkiverse.fluentjdbc.test;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.codejargon.fluentjdbc.api.mapper.ObjectMappers;
import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;

class InaccessibleRecordTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class).addClass(PrivateRecord.class))
            .assertException(error -> {
                var cause = error;
                while (cause.getCause() != null) {
                    cause = cause.getCause();
                }
                assertTrue(cause.getMessage().contains("private"), cause.toString());
            });

    @Test
    void rejectsPrivateRecord() {
    }

    // only scanned at build time, never called
    void usage(ObjectMappers objectMappers) {
        objectMappers.forClass(PrivateRecord.class);
    }

    private record PrivateRecord(String value) {
    }
}
