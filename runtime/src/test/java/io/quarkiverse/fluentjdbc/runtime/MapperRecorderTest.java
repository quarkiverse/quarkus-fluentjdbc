package io.quarkiverse.fluentjdbc.runtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.quarkus.core.StartContext;

class MapperRecorderTest {

    @Test
    void registersMapperAndRemovesItOnStop() {
        var mapper = mapper();
        var stopTasks = new ArrayList<Runnable>();
        try {
            MapperRecorder.register(mapper, context(stopTasks));

            assertThat(MapperRegistry.find(MapperRecorderTest.class)).isSameAs(mapper);
            assertThat(stopTasks).hasSize(1);

            stopTasks.getFirst().run();

            assertThatThrownBy(() -> MapperRegistry.find(MapperRecorderTest.class))
                    .isInstanceOf(IllegalArgumentException.class);
        } finally {
            stopTasks.forEach(Runnable::run);
        }
    }

    @Test
    void stoppingOldRegistrationDoesNotRemoveReplacement() {
        var originalStopTasks = new ArrayList<Runnable>();
        var replacementStopTasks = new ArrayList<Runnable>();
        var replacement = mapper();
        try {
            MapperRecorder.register(mapper(), context(originalStopTasks));
            MapperRecorder.register(replacement, context(replacementStopTasks));

            originalStopTasks.getFirst().run();

            assertThat(MapperRegistry.find(MapperRecorderTest.class)).isSameAs(replacement);

            replacementStopTasks.getFirst().run();

            assertThatThrownBy(() -> MapperRegistry.find(MapperRecorderTest.class))
                    .isInstanceOf(IllegalArgumentException.class);
        } finally {
            originalStopTasks.forEach(Runnable::run);
            replacementStopTasks.forEach(Runnable::run);
        }
    }

    private static GeneratedMapper<?> mapper() {
        return (GeneratedMapper<?>) Proxy.newProxyInstance(MapperRecorderTest.class.getClassLoader(),
                new Class<?>[] { GeneratedMapper.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "type" -> MapperRecorderTest.class;
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    private static StartContext context(List<Runnable> stopTasks) {
        return (StartContext) Proxy.newProxyInstance(MapperRecorderTest.class.getClassLoader(),
                new Class<?>[] { StartContext.class }, (proxy, method, args) -> {
                    if (method.getName().equals("onStop")) {
                        stopTasks.add((Runnable) args[0]);
                        return null;
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }
}
