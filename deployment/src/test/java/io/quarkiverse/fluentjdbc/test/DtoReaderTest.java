package io.quarkiverse.fluentjdbc.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.fasterxml.jackson.annotation.JacksonAnnotationsInside;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

import io.quarkiverse.fluentjdbc.runtime.DtoParams;
import io.quarkiverse.fluentjdbc.runtime.GeneratedDtoReader;
import io.quarkiverse.fluentjdbc.runtime.repository.DynamicQuery;
import io.quarkus.test.QuarkusExtensionTest;
import io.vertx.core.json.JsonObject;

/**
 * Tests that {@link DynamicQuery#paramsFromDto(Object, Object...)} reads a DTO with a generated class, and that Map and
 * JsonObject
 * are read as they are. Jackson annotations on the DTO are ignored.
 */
class DtoReaderTest {

    private static final String READER_SUFFIX = "$$FluentJdbcDtoReader";

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(Criteria.class, OptionalCriteria.class, Pojo.class, PojoParent.class,
                            Kind.class, MapDto.class, ArrayDto.class, AnnotatedDto.class,
                            AnnotatedParent.class, AnnotatedChild.class,
                            ArrayRecord.class, BundleDto.class, Renamed.class)
                    .addAsResource("application.properties"));

    @Test
    void readsRecordWithGeneratedReader() {
        var result = new DynamicQuery()
                .selectClauses("name = :name", "amount = :amount", "kind = :kind")
                .paramsFromDto(new Criteria("apple", 3, Kind.SWEET))
                .build();

        assertEquals(List.of("apple", 3, "SWEET"), result.parameters());
        assertReaderGenerated(Criteria.class, true);
    }

    @Test
    void unwrapsOptional() {
        var result = new DynamicQuery()
                .selectClauses("name = :name", "kind = :kind")
                .paramsFromDto(new OptionalCriteria(Optional.of("apple"), Optional.empty()))
                .build();

        assertEquals(List.of("apple"), result.parameters());
    }

    @Test
    void appliesNameFilterAndOtherParams() {
        var result = new DynamicQuery()
                .selectClauses("name = :name", "amount = :amount")
                .paramsFromDto(new Criteria("apple", 3, null), name -> !name.equals("amount"), 7)
                .build();

        assertEquals(List.of("apple", 7), result.parameters());
    }

    @Test
    void readsPojoWithPrivateFieldsIncludingInheritedOnes() {
        var pojo = new Pojo("apple", 3);
        pojo.setParentValue("parent");

        var result = new DynamicQuery()
                .selectClauses("parentValue = :parentValue", "name = :name", "amount = :amount")
                .paramsFromDto(pojo)
                .build();

        assertEquals(List.of("parent", "apple", 3), result.parameters());
        assertReaderGenerated(Pojo.class, true);
    }

    @Test
    void toMapReadsAllFieldsWithGeneratedReader() {
        var map = DtoParams.toMap(new MapDto("apple", 3, Kind.SOUR));
        map.put("id", 1);

        assertEquals(Map.of("name", "apple", "amount", 3, "kind", "SOUR", "id", 1), map);
        assertEquals(List.of("name", "amount", "kind", "id"), List.copyOf(map.keySet()));
        assertReaderGenerated(MapDto.class, true);
    }

    @Test
    void readsMultidimensionalArraysAndKeepsFinalFields() throws Exception {
        var dto = new ArrayDto(new String[][] { { "apple" } }, new int[][][] { { { 3 } } });
        var values = DtoParams.toMap(dto);
        assertEquals("apple", ((String[][]) values.get("names"))[0][0]);
        assertEquals(3, ((int[][][]) values.get("counts"))[0][0][0]);
        assertReaderGenerated(ArrayDto.class, true);
        assertTrue(Modifier.isFinal(ArrayDto.class.getDeclaredField("names").getModifiers()));
        var record = DtoParams.toMap(new ArrayRecord(new String[][] { { "pear" } }));
        assertEquals("pear", ((String[][]) record.get("names"))[0][0]);
        assertReaderGenerated(ArrayRecord.class, true);
    }

    @Test
    void ignoresJsonAnnotationsOnRecordsAndParents() {
        assertEquals(Map.of("name", "apple", "secret", "secret"), DtoParams.toMap(new AnnotatedDto("apple", "secret")));
        assertEquals(Map.of("name", "pear"), DtoParams.toMap(new AnnotatedChild()));
        assertEquals(Map.of("name", "kiwi"), DtoParams.toMap(new BundleDto("kiwi")));
        assertReaderGenerated(AnnotatedDto.class, true);
        assertReaderGenerated(AnnotatedChild.class, true);
        assertReaderGenerated(BundleDto.class, true);
    }

    @Test
    void readsMapAndJsonObject() {
        var map = new DynamicQuery()
                .selectClauses("name = :name", "amount = :amount")
                .paramsFromDto(Map.of("name", "apple", "amount", 3))
                .build();
        var json = new DynamicQuery()
                .selectClauses("name = :name", "amount = :amount")
                .paramsFromDto(new JsonObject().put("name", "apple").put("amount", 3))
                .build();

        assertEquals(List.of("apple", 3), json.parameters());
        assertEquals(2, map.parameters().size());
        assertEquals(Map.of("name", "apple"), DtoParams.toMap(new JsonObject().put("name", "apple")));
    }

    @Test
    void callerCannotChangeGeneratedReaderNames() throws Exception {
        var type = Class.forName(MapDto.class.getName() + READER_SUFFIX);
        var reader = (GeneratedDtoReader<?>) type.getConstructor().newInstance();
        reader.fieldNames()[0] = "changed";
        assertEquals("name", reader.fieldNames()[0]);
    }

    private static void assertReaderGenerated(Class<?> dto, boolean expected) {
        var readerName = dto.getName() + READER_SUFFIX;
        if (expected) {
            try {
                Class.forName(readerName, false, dto.getClassLoader());
            } catch (ClassNotFoundException e) {
                throw new AssertionError("Expected generated reader " + readerName, e);
            }
        } else {
            assertThrows(ClassNotFoundException.class, () -> Class.forName(readerName, false, dto.getClassLoader()));
        }
    }

    public enum Kind {
        SWEET,
        SOUR
    }

    public record Criteria(String name, Integer amount, Kind kind) {
    }

    public record OptionalCriteria(Optional<String> name, Optional<Kind> kind) {
    }

    public record MapDto(String name, Integer amount, Kind kind) {
    }

    public static class ArrayDto {
        private final String[][] names;
        private final int[][][] counts;

        ArrayDto(String[][] names, int[][][] counts) {
            this.names = names;
            this.counts = counts;
        }
    }

    public record AnnotatedDto(@JsonProperty("renamed") String name, @JsonIgnore String secret) {
    }

    public record ArrayRecord(String[][] names) {
    }

    @JacksonAnnotationsInside
    @JsonProperty("renamed")
    @Retention(RetentionPolicy.RUNTIME)
    public @interface Renamed {
    }

    public record BundleDto(@Renamed String name) {
    }

    public static class AnnotatedParent {
        @JsonProperty("renamed")
        public String name = "pear";
    }

    public static class AnnotatedChild extends AnnotatedParent {
    }

    public static class PojoParent {
        private String parentValue;

        public String getParentValue() {
            return this.parentValue;
        }

        public void setParentValue(String parentValue) {
            this.parentValue = parentValue;
        }
    }

    public static class Pojo extends PojoParent {
        private final String name;
        private final int amount;

        public Pojo(String name, int amount) {
            this.name = name;
            this.amount = amount;
        }

        public String getName() {
            return this.name;
        }

        public int getAmount() {
            return this.amount;
        }
    }
}
