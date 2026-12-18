package io.quarkiverse.fluentjdbc.runtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Proxy;
import java.sql.ResultSet;
import java.util.Map;
import java.util.Optional;

import org.codejargon.fluentjdbc.api.mapper.ObjectMapperRsExtractor;
import org.junit.jupiter.api.Test;

@SuppressWarnings("rawtypes")
class MapperSupportTest {

    static final Map<Class, ObjectMapperRsExtractor> EXTRACTORS = Map.of(String.class, (rs, i) -> rs.getString(i));

    @Test
    void usesExtractorForType() throws Exception {
        assertThat(MapperSupport.read(resultSet("apple", false), 1, String.class, EXTRACTORS)).isEqualTo("apple");
    }

    @Test
    void fallsBackToGetObject() throws Exception {
        assertThat(MapperSupport.read(resultSet(12, false), 1, Integer.class, EXTRACTORS)).isEqualTo(12);
    }

    @Test
    void returnsNullForSqlNullAndMissingColumn() throws Exception {
        assertThat(MapperSupport.read(resultSet(null, true), 1, String.class, EXTRACTORS)).isNull();
        assertThat(MapperSupport.read(resultSet("apple", false), 0, String.class, EXTRACTORS)).isNull();
    }

    @Test
    void returnsDefaultsForPrimitives() throws Exception {
        assertThat(MapperSupport.read(resultSet(null, true), 1, int.class, EXTRACTORS)).isEqualTo(0);
        assertThat(MapperSupport.read(resultSet(null, true), 0, boolean.class, EXTRACTORS)).isEqualTo(false);
        assertThat(MapperSupport.read(resultSet(null, true), 0, double.class, EXTRACTORS)).isEqualTo(0d);
    }

    @Test
    void readsOptionals() throws Exception {
        assertThat(MapperSupport.readOptional(resultSet("apple", false), 1, String.class, EXTRACTORS))
                .isEqualTo(Optional.of("apple"));
        assertThat(MapperSupport.readOptional(resultSet(null, true), 1, String.class, EXTRACTORS)).isEmpty();
        assertThatThrownBy(() -> MapperSupport.readOptional(resultSet(12, false), 1, Long.class, EXTRACTORS))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void findsOnlyRegisteredMappers() {
        assertThatThrownBy(() -> MapperRegistry.find(MapperSupportTest.class))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(MapperSupportTest.class.getName())
                .hasMessageContaining("class literal");
    }

    static ResultSet resultSet(Object value, boolean wasNull) {
        return (ResultSet) Proxy.newProxyInstance(MapperSupportTest.class.getClassLoader(), new Class<?>[] { ResultSet.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "getString", "getObject" -> value;
                    case "wasNull" -> wasNull;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }
}
