package io.quarkiverse.fluentjdbc.runtime;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.util.List;

import org.junit.jupiter.api.Test;

class JsonObjectMapperTest {

    JsonObjectMapper mapper = new JsonObjectMapper();

    @Test
    void mapsColumnsToJsonObject() throws Exception {
        var json = this.mapper.map(resultSet(List.of("id", "name"), List.of(1, "apple")));

        assertThat(json.getInteger("id")).isEqualTo(1);
        assertThat(json.getString("name")).isEqualTo("apple");
    }

    @Test
    void namesUnnamedColumnsByIndex() throws Exception {
        var json = this.mapper.map(resultSet(List.of("?column?", "2", " ", "name"), List.of(1, 2, 3, "apple")));

        assertThat(json.fieldNames()).containsExactly("column_1", "column_2", "column_3", "name");
        assertThat(json.getInteger("column_2")).isEqualTo(2);
    }

    @Test
    void namesNullLabelByIndex() {
        assertThat(JsonObjectMapper.columnName(null, 4)).isEqualTo("column_4");
    }

    static ResultSet resultSet(List<String> labels, List<Object> values) {
        var metadata = (ResultSetMetaData) Proxy.newProxyInstance(JsonObjectMapperTest.class.getClassLoader(),
                new Class<?>[] { ResultSetMetaData.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "getColumnCount" -> labels.size();
                    case "getColumnLabel" -> labels.get((int) args[0] - 1);
                    default -> throw new UnsupportedOperationException(method.getName());
                });

        return (ResultSet) Proxy.newProxyInstance(JsonObjectMapperTest.class.getClassLoader(),
                new Class<?>[] { ResultSet.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "getMetaData" -> metadata;
                    case "getObject" -> values.get((int) args[0] - 1);
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }
}
