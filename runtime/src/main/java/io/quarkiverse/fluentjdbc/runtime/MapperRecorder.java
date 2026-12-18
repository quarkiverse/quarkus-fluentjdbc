package io.quarkiverse.fluentjdbc.runtime;

import io.quarkus.core.StartContext;

public class MapperRecorder {

    public static void register(GeneratedMapper<?> mapper, StartContext context) {
        var type = mapper.type();
        MapperRegistry.register(type, mapper);
        context.onStop(() -> MapperRegistry.unregister(type, mapper));
    }
}
