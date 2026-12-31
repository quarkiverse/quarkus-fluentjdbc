package io.quarkiverse.fluentjdbc.runtime.repository;

import io.quarkus.core.StartContext;

public class RepositoryRecorder {

    public static void register(String repositoryClassName, Class<?> entity, StartContext context) {
        RepositoryRegistry.register(repositoryClassName, entity);
        context.onStop(() -> RepositoryRegistry.unregister(repositoryClassName, entity));
    }
}
