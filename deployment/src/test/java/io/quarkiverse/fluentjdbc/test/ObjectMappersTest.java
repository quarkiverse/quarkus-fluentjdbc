package io.quarkiverse.fluentjdbc.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.codejargon.fluentjdbc.api.FluentJdbc;
import org.codejargon.fluentjdbc.api.mapper.ObjectMappers;
import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.runtime.Startup;
import io.quarkus.test.QuarkusExtensionTest;

/**
 * Tests the default {@link ObjectMappers} of the extension.
 */
class ObjectMappersTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(Fruit.class, Pojo.class, Child.class, Parent.class, OptionalValues.class, PrimitiveValues.class,
                            ArrayValues.class,
                            Unregistered.class, FruitRepository.class)
                    .addAsResource("application.properties"));

    @Inject
    FluentJdbc jdbc;

    @Inject
    ObjectMappers objectMappers;

    @Inject
    FruitRepository repository;

    @Test
    void mapsRecord() {
        var fruit = this.jdbc.query()
                .select("select 'apple' as name, 'sweet' as fruit_type")
                .singleResult(this.objectMappers.forClass(Fruit.class));

        assertEquals(new Fruit("apple", "sweet"), fruit);
    }

    @Test
    void mapsRecordWithInjectedObjectMappersInBean() {
        assertEquals(new Fruit("pear", "juicy"), this.repository.find());
    }

    @Test
    void mapsRecordDuringStartup() {
        assertEquals(new Fruit("pear", "juicy"), this.repository.initialFruit());
    }

    @Test
    void cachesMappers() {
        assertSame(this.objectMappers.forClass(Fruit.class), this.objectMappers.forClass(Fruit.class));
    }

    @Test
    void mapsPojoWithPrivateFields() {
        var pojo = this.jdbc.query()
                .select("select 'apple' as name, 'sweet' as fruit_type, 3 as amount")
                .singleResult(this.objectMappers.forClass(Pojo.class));

        assertEquals("apple", pojo.name());
        assertEquals("sweet", pojo.fruitType());
        assertEquals(3, pojo.amount());
        assertEquals("initial", pojo.untouched());
    }

    @Test
    void mapsInheritedFields() {
        var child = this.jdbc.query()
                .select("select 'apple' as name, 'sweet' as fruit_type, 'red' as colour, 4 as id")
                .singleResult(this.objectMappers.forClass(Child.class));

        assertEquals("red", child.colour());
        assertEquals("apple", child.name());
        assertEquals("sweet", child.fruitType());
        assertEquals(4, child.id());
    }

    @Test
    void mapsNullsAndMissingColumns() {
        var fruit = this.jdbc.query()
                .select("select null::text as name")
                .singleResult(this.objectMappers.forClass(Fruit.class));
        assertEquals(new Fruit(null, null), fruit);

        var values = this.jdbc.query()
                .select("select null::integer as amount, null::bigint as wide")
                .singleResult(this.objectMappers.forClass(PrimitiveValues.class));
        assertEquals(new PrimitiveValues(0, 0, 0f), values);
    }

    @Test
    void mapsPrimitives() {
        var values = this.jdbc.query()
                .select("select 5 as amount, 6 as wide, 2.5::real as ratio")
                .singleResult(this.objectMappers.forClass(PrimitiveValues.class));

        assertEquals(new PrimitiveValues(5, 6, 2.5f), values);
    }

    @Test
    void mapsOptionals() {
        var present = this.jdbc.query()
                .select("select 'apple' as name, 7 as amount")
                .singleResult(this.objectMappers.forClass(OptionalValues.class));
        assertEquals(new OptionalValues(Optional.of("apple"), Optional.of(7)), present);

        var absent = this.jdbc.query()
                .select("select null::text as name, null::integer as amount")
                .singleResult(this.objectMappers.forClass(OptionalValues.class));
        assertEquals(new OptionalValues(Optional.empty(), Optional.empty()), absent);
    }

    @Test
    void mapsRecordWithMultidimensionalArrayComponents() {
        var values = this.jdbc.query().select("select 1 as unrelated")
                .singleResult(this.objectMappers.forClass(ArrayValues.class));
        assertNull(values.names());
        assertNull(values.numbers());
        assertEquals(Optional.empty(), values.optional());
    }

    @Test
    void failsClearlyForClassWithoutClassLiteral() {
        Class<Unregistered> dynamicType = Unregistered.class;
        var error = assertThrows(IllegalArgumentException.class, () -> this.objectMappers.forClass(dynamicType));
        assertTrue(error.getMessage().contains(Unregistered.class.getName()));
        assertTrue(error.getMessage().contains("class literal"));
    }

    @ApplicationScoped
    @Startup
    public static class FruitRepository {

        @Inject
        FluentJdbc jdbc;

        @Inject
        ObjectMappers objectMappers;

        Fruit initialFruit;

        @PostConstruct
        void initialize() {
            this.initialFruit = find();
        }

        Fruit initialFruit() {
            return this.initialFruit;
        }

        Fruit find() {
            return this.jdbc.query()
                    .select("select 'pear' as name, 'juicy' as fruit_type")
                    .singleResult(this.objectMappers.forClass(Fruit.class));
        }
    }

    public record Fruit(String name, String fruitType) {
    }

    record Unregistered(String name) {
    }

    record PrimitiveValues(int amount, long wide, float ratio) {
    }

    record OptionalValues(Optional<String> name, Optional<Integer> amount) {
    }

    record ArrayValues(String[][] names, int[][][] numbers, Optional<String[][]> optional) {
    }

    public static class Pojo {

        private String name;
        private String fruitType;
        private int amount;
        private String untouched = "initial";

        String name() {
            return this.name;
        }

        String fruitType() {
            return this.fruitType;
        }

        int amount() {
            return this.amount;
        }

        String untouched() {
            return this.untouched;
        }
    }

    public static class Parent {

        private String name;
        protected String fruitType;
        private int id;

        String name() {
            return this.name;
        }

        String fruitType() {
            return this.fruitType;
        }

        int id() {
            return this.id;
        }
    }

    public static class Child extends Parent {

        private String colour;

        String colour() {
            return this.colour;
        }
    }
}
