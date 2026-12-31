package io.quarkiverse.fluentjdbc.runtime.repository;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Holds the entity class of every {@link FluentRepository} subclass, as found at build time, so that the type argument does
 * not have to be read with reflection.
 */
public final class RepositoryRegistry {

    private static final ConcurrentHashMap<String, Class<?>> ENTITIES = new ConcurrentHashMap<>();

    private RepositoryRegistry() {
    }

    static void register(String repositoryClassName, Class<?> entity) {
        ENTITIES.put(repositoryClassName, entity);
    }

    static void unregister(String repositoryClassName, Class<?> entity) {
        ENTITIES.remove(repositoryClassName, entity);
    }

    /**
     * Finds the entity of a repository class, or of its closest superclass that has one (a CDI generated subclass is not known
     * at build time).
     */
    static Class<?> entityOf(Class<?> repositoryClass) {
        for (Class<?> type = repositoryClass; type != null && type != FluentRepository.class; type = type.getSuperclass()) {
            var entity = ENTITIES.get(type.getName());
            if (entity != null) {
                return entity;
            }
        }
        throw new IllegalStateException("The entity of " + repositoryClass.getName() + " is unknown. Declare it as"
                + " 'extends FluentRepository<Entity, Id>' with concrete type arguments, in a class of the application.");
    }
}
