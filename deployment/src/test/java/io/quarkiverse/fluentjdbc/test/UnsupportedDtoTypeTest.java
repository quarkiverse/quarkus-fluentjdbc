package io.quarkiverse.fluentjdbc.test;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.fluentjdbc.runtime.repository.DynamicQuery;
import io.quarkus.test.QuarkusExtensionTest;

class UnsupportedDtoTypeTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class).addClasses(Caller.class, Criteria.class))
            .assertException(error -> {
                var cause = error;
                while (cause.getCause() != null) {
                    cause = cause.getCause();
                }
                assertTrue(cause.getMessage().contains(Caller.class.getName() + ".build"), cause.toString());
            });

    @Test
    void failsTheBuildWhenTheStaticTypeOfTheDtoIsObject() {
    }

    public record Criteria(String name) {
    }

    public static class Caller {
        static Object dto = new Criteria("apple");

        static DynamicQuery.QueryResult build() {
            return new DynamicQuery().selectClauses("name = :name").paramsFromDto(dto).build();
        }
    }
}
