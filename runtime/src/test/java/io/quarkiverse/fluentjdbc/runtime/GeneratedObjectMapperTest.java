package io.quarkiverse.fluentjdbc.runtime;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.codejargon.fluentjdbc.api.mapper.ObjectMapperRsExtractor;
import org.junit.jupiter.api.Test;

class GeneratedObjectMapperTest {

    @Test
    void conversionCacheDoesNotGrowForUnboundedColumnLabels() throws Exception {
        var conversions = new AtomicInteger();
        var mapper = new GeneratedObjectMapper<>(new TestMapper(), Map.of(), name -> {
            conversions.incrementAndGet();
            return name;
        });
        for (int i = 0; i < 300; i++) {
            mapper.map(resultSet("column" + i));
        }
        var before = conversions.get();
        mapper.map(resultSet("column299"));
        mapper.map(resultSet("column299"));
        assertThat(conversions.get() - before).isEqualTo(2);
    }

    private static ResultSet resultSet(String label) {
        var metadata = (ResultSetMetaData) Proxy.newProxyInstance(ResultSetMetaData.class.getClassLoader(),
                new Class<?>[] { ResultSetMetaData.class }, (proxy, method, args) -> switch (method.getName()) {
                    case "getColumnCount" -> 1;
                    case "getColumnLabel" -> label;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        return (ResultSet) Proxy.newProxyInstance(ResultSet.class.getClassLoader(), new Class<?>[] { ResultSet.class },
                (proxy, method, args) -> {
                    if (method.getName().equals("getMetaData")) {
                        return metadata;
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    private static final class TestMapper implements GeneratedMapper<Object> {

        @Override
        public Class<Object> type() {
            return Object.class;
        }

        @Override
        public String[] fieldNames() {
            return new String[] { "id" };
        }

        @Override
        @SuppressWarnings("rawtypes")
        public Object[] readFields(ResultSet rs, int[] columns, Map<Class, ObjectMapperRsExtractor> extractors) {
            return new Object[1];
        }

        @Override
        @SuppressWarnings("rawtypes")
        public Object create(ResultSet rs, int[] columns, Map<Class, ObjectMapperRsExtractor> extractors) {
            return new Object();
        }
    }
}
