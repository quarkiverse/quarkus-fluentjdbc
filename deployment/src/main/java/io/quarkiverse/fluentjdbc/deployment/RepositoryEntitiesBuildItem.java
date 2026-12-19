package io.quarkiverse.fluentjdbc.deployment;

import java.util.Map;

import io.quarkus.builder.item.SimpleBuildItem;

/**
 * The entity of every repository that extends {@code FluentRepository}, by repository class name. The entities need a
 * generated mapper and reader.
 */
public final class RepositoryEntitiesBuildItem extends SimpleBuildItem {

    private final Map<String, String> entityByRepository;

    public RepositoryEntitiesBuildItem(Map<String, String> entityByRepository) {
        this.entityByRepository = Map.copyOf(entityByRepository);
    }

    public Map<String, String> entityByRepository() {
        return entityByRepository;
    }
}
