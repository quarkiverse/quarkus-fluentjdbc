package io.quarkiverse.fluentjdbc.deployment;

import java.lang.constant.ClassDesc;
import java.util.LinkedHashMap;

import org.jboss.jandex.ClassType;
import org.jboss.jandex.DotName;
import org.jboss.jandex.ParameterizedType;

import io.quarkiverse.fluentjdbc.runtime.repository.FluentRepository;
import io.quarkiverse.fluentjdbc.runtime.repository.RepositoryRecorder;
import io.quarkus.arc.ArcContainer;
import io.quarkus.arc.deployment.UnremovableBeanBuildItem;
import io.quarkus.core.Phase;
import io.quarkus.core.deployment.service.ServiceRegistrar;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.builditem.CombinedIndexBuildItem;

/**
 * Finds the entity type of every class that extends {@code FluentRepository<Entity, Id>} directly, so that the repository
 * knows its entity type at runtime without reflection on generic signatures.
 */
public class FluentRepositoryProcessor {

    private static final DotName FLUENT_REPOSITORY = DotName.createSimple(FluentRepository.class.getName());

    @BuildStep
    UnremovableBeanBuildItem keepRepositories() {
        return UnremovableBeanBuildItem.beanTypes(FLUENT_REPOSITORY);
    }

    @BuildStep
    RepositoryEntitiesBuildItem findRepositories(CombinedIndexBuildItem combinedIndex, ServiceRegistrar services) {
        var entities = new LinkedHashMap<String, String>();
        for (var repository : combinedIndex.getIndex().getAllKnownSubclasses(FLUENT_REPOSITORY)) {
            if (!FLUENT_REPOSITORY.equals(repository.superName())) {
                continue;
            }
            var superType = repository.superClassType();
            if (!(superType instanceof ParameterizedType parameterized) || parameterized.arguments().isEmpty()
                    || !(parameterized.arguments().get(0) instanceof ClassType entity)) {
                throw new IllegalStateException(
                        "%s must extend FluentRepository with a concrete entity type, like FluentRepository<Fruit, UUID>"
                                .formatted(repository.name()));
            }
            var repositoryName = repository.name().toString();
            var entityName = entity.name().toString();
            entities.put(repositoryName, entityName);

            // A Class constant is loaded by the JVM from the constant pool, without reflection.
            Object entityClass = ClassDesc.of(entityName);
            services.forService(java.util.List.of("io.quarkiverse.fluentjdbc.repository", repositoryName))
                    .atPhase(Phase.STATIC_INIT)
                    .before(ArcContainer.class)
                    .onStart(context -> RepositoryRecorder.register(repositoryName, (Class<?>) entityClass, context));
        }
        return new RepositoryEntitiesBuildItem(entities);
    }
}
