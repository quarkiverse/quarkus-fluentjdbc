package io.quarkiverse.fluentjdbc.runtime;

import io.quarkus.core.StartContext;

public class DtoReaderRecorder {

    public static void register(GeneratedDtoReader<?> reader, StartContext context) {
        var type = reader.type();
        DtoReaderRegistry.register(type, reader);
        context.onStop(() -> DtoReaderRegistry.unregister(type, reader));
    }
}
