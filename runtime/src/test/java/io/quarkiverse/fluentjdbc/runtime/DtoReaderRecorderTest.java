package io.quarkiverse.fluentjdbc.runtime;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import io.quarkiverse.fluentjdbc.runtime.repository.DynamicQuery;
import io.quarkus.core.StartContext;

class DtoReaderRecorderTest {

    record Dto(String name, Integer age, Optional<String> city, Color color) {
    }

    enum Color {
        RED
    }

    @Test
    void registersReaderAndRemovesItOnStop() {
        var reader = reader();
        var stopTasks = new ArrayList<Runnable>();
        try {
            DtoReaderRecorder.register(reader, context(stopTasks));

            assertThat(DtoReaderRegistry.find(Dto.class)).isSameAs(reader);

            stopTasks.getFirst().run();

            assertThat(DtoReaderRegistry.find(Dto.class)).isNull();
        } finally {
            stopTasks.forEach(Runnable::run);
        }
    }

    @Test
    void stoppingOldRegistrationDoesNotRemoveReplacement() {
        var originalStopTasks = new ArrayList<Runnable>();
        var replacementStopTasks = new ArrayList<Runnable>();
        var replacement = reader();
        try {
            DtoReaderRecorder.register(reader(), context(originalStopTasks));
            DtoReaderRecorder.register(replacement, context(replacementStopTasks));

            originalStopTasks.getFirst().run();

            assertThat(DtoReaderRegistry.find(Dto.class)).isSameAs(replacement);
        } finally {
            originalStopTasks.forEach(Runnable::run);
            replacementStopTasks.forEach(Runnable::run);
        }
    }

    @Test
    void cachesReaderFieldNamesForRepeatedConversions() {
        var calls = new AtomicInteger();
        var reader = new GeneratedDtoReader<Dto>() {
            public Class<Dto> type() {
                return Dto.class;
            }

            public String[] fieldNames() {
                calls.incrementAndGet();
                return new String[] { "name" };
            }

            public Object[] values(Dto dto) {
                return new Object[] { dto.name() };
            }
        };
        var stopTasks = new ArrayList<Runnable>();
        try {
            DtoReaderRecorder.register(reader, context(stopTasks));
            DtoParams.toMap(new Dto("Alice", null, Optional.empty(), Color.RED));
            DtoParams.toMap(new Dto("Bob", null, Optional.empty(), Color.RED));

            assertThat(calls).hasValue(1);
        } finally {
            stopTasks.forEach(Runnable::run);
        }
    }

    @Test
    void dynamicQueryUsesRegisteredReader() {
        var stopTasks = new ArrayList<Runnable>();
        try {
            DtoReaderRecorder.register(reader(), context(stopTasks));

            var result = new DynamicQuery()
                    .selectClauses("name = :name", "age = :age", "city = :city", "color = :color")
                    .paramsFromDto(new Dto("Alice", null, Optional.of("Berlin"), Color.RED),
                            field -> !field.equals("name"))
                    .build();

            // clauses of filtered-out (name) and null (age) values are dropped
            assertThat(result.query()).isEqualTo("(city = ?) and (color = ?)");
            assertThat(result.parameters()).containsExactly("Berlin", "RED");
        } finally {
            stopTasks.forEach(Runnable::run);
        }
    }

    private static GeneratedDtoReader<?> reader() {
        return new GeneratedDtoReader<Dto>() {
            @Override
            public Class<Dto> type() {
                return Dto.class;
            }

            @Override
            public String[] fieldNames() {
                return new String[] { "name", "age", "city", "color" };
            }

            @Override
            public Object[] values(Dto dto) {
                return new Object[] { dto.name(), dto.age(), dto.city(), dto.color() };
            }
        };
    }

    private static StartContext context(List<Runnable> stopTasks) {
        return (StartContext) Proxy.newProxyInstance(DtoReaderRecorderTest.class.getClassLoader(),
                new Class<?>[] { StartContext.class }, (proxy, method, args) -> {
                    if (method.getName().equals("onStop")) {
                        stopTasks.add((Runnable) args[0]);
                        return null;
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }
}
