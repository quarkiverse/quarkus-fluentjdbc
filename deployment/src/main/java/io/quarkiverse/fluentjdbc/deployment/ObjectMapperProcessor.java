package io.quarkiverse.fluentjdbc.deployment;

import static java.lang.constant.ConstantDescs.BSM_INVOKE;
import static java.lang.constant.ConstantDescs.DEFAULT_NAME;

import java.lang.constant.ClassDesc;
import java.lang.constant.DynamicConstantDesc;
import java.lang.constant.MethodHandleDesc;
import java.lang.reflect.Modifier;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.DotName;
import org.jboss.jandex.IndexView;

import io.quarkiverse.fluentjdbc.runtime.GeneratedMapper;
import io.quarkiverse.fluentjdbc.runtime.MapperRecorder;
import io.quarkus.arc.ArcContainer;
import io.quarkus.core.Phase;
import io.quarkus.core.deployment.service.ServiceRegistrar;
import io.quarkus.deployment.GeneratedClassGizmo2Adaptor;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.builditem.ApplicationIndexBuildItem;
import io.quarkus.deployment.builditem.BytecodeTransformerBuildItem;
import io.quarkus.deployment.builditem.CombinedIndexBuildItem;
import io.quarkus.deployment.builditem.GeneratedClassBuildItem;
import io.quarkus.deployment.builditem.GeneratedResourceBuildItem;
import io.quarkus.deployment.builditem.GeneratedServiceProviderBuildItem;
import io.quarkus.deployment.builditem.nativeimage.ConstantBootstrapBuildItem;
import io.quarkus.gizmo2.Gizmo;

/**
 * Generates a mapper for every class that is used in an {@code objectMappers.forClass(X.class)} in the application, and
 * registers it during static initialization. Also makes FluentJdbc's {@code ObjectMappers.forClass} use those mappers
 * instead of reflection.
 */
public class ObjectMapperProcessor {

    /** Repository projections the runtime maps itself, so no mapper is generated. */
    private static final Set<String> PROJECTIONS_WITHOUT_MAPPER = Set.of(Map.class.getName(), "io.vertx.core.json.JsonObject");

    /**
     * @param samePackageAsMapper false if the class is a superclass in another package than the mapper
     * @param openConstructor whether the class itself is mapped
     */
    private record Access(boolean samePackageAsMapper, boolean openConstructor) {

        Access merge(Access other) {
            return new Access(this.samePackageAsMapper && other.samePackageAsMapper,
                    this.openConstructor || other.openConstructor);
        }
    }

    @BuildStep
    void generateAndRegisterMappers(ApplicationIndexBuildItem applicationIndex,
            CombinedIndexBuildItem combinedIndex,
            BuildProducer<GeneratedClassBuildItem> generatedClasses,
            BuildProducer<GeneratedResourceBuildItem> generatedResources,
            BuildProducer<GeneratedServiceProviderBuildItem> generatedServiceProviders,
            BuildProducer<ConstantBootstrapBuildItem> constantBootstraps,
            BuildProducer<BytecodeTransformerBuildItem> transformers,
            RepositoryEntitiesBuildItem repositories,
            ServiceRegistrar services) {

        var classLoader = Thread.currentThread().getContextClassLoader();
        var generator = new ObjectMapperGenerator(Gizmo.create(new GeneratedClassGizmo2Adaptor(generatedClasses,
                generatedResources, generatedServiceProviders, constantBootstraps, true)));
        var index = combinedIndex.getIndex();
        var accessByClass = new LinkedHashMap<String, Access>();

        for (var className : withRepositoryEntities(
                ObjectMapperCallSites.find(applicationIndex.getIndex().getKnownClasses(), index, classLoader), repositories)) {
            var mapped = mappedClass(className, index);
            if (mapped.isRecord()) {
                generator.generateRecordMapper(mapped);
            } else {
                var hierarchy = hierarchy(mapped, index);
                for (var type : hierarchy) {
                    for (var field : type.unsortedFields()) {
                        if (!Modifier.isStatic(field.flags()) && !field.isSynthetic() && Modifier.isFinal(field.flags())) {
                            throw error(className, "final field %s.%s cannot be written safely; use a record or mutable field"
                                    .formatted(type.name(), field.name()));
                        }
                    }
                }
                generator.generateClassMapper(hierarchy);
                for (var type : hierarchy) {
                    var name = type.name().toString();
                    var access = new Access(type == mapped || ClassHierarchy.samePackage(type, mapped), type == mapped);
                    accessByClass.merge(name, access, Access::merge);
                }
            }
            // Service captures emit ConstantDesc values as JVM constants, constructing the mapper without reflection.
            Object mapper = DynamicConstantDesc.ofNamed(BSM_INVOKE, DEFAULT_NAME, ClassDesc.of(GeneratedMapper.class.getName()),
                    MethodHandleDesc.ofConstructor(ClassDesc.of(ObjectMapperGenerator.mapperName(className))));
            services.forService(List.of("io.quarkiverse.fluentjdbc.mapper", className))
                    .atPhase(Phase.STATIC_INIT)
                    .before(ArcContainer.class)
                    .onStart(context -> MapperRecorder.register((GeneratedMapper<?>) mapper, context));
        }

        accessByClass.forEach((name, access) -> transformers.produce(new BytecodeTransformerBuildItem(name,
                (className, visitor) -> new FieldAccessTransformer(visitor, access.samePackageAsMapper(),
                        access.openConstructor()))));
    }

    @BuildStep
    BytecodeTransformerBuildItem mapWithoutReflectionInObjectMappers() {
        return new BytecodeTransformerBuildItem(ObjectMappersTransformer.CLASS_NAME, ObjectMappersTransformer::new);
    }

    private static ClassInfo mappedClass(String className, IndexView index) {
        var mapped = index.getClassByName(DotName.createSimple(className));
        if (mapped == null) {
            throw error(className,
                    "the class is not in the Quarkus index (add it to the application, or to a dependency with a Jandex index)");
        }
        if (mapped.isRecord()) {
            if (ClassHierarchy.isPrivate(mapped, index) || Modifier.isPrivate(mapped.canonicalRecordConstructor().flags())) {
                throw error(className,
                        "a private record, enclosing class or canonical constructor cannot be accessed by the generated mapper");
            }
            return mapped;
        }
        if (mapped.isInterface() || mapped.isEnum() || mapped.isAnnotation() || Modifier.isAbstract(mapped.flags())) {
            throw error(className, "it cannot be instantiated, because it is an interface, enum or abstract class");
        }
        if (mapped.constructors().stream().noneMatch(constructor -> constructor.parametersCount() == 0)) {
            throw error(className,
                    "it is not a record and has no no-arg constructor (an inner class always needs its enclosing instance)");
        }
        return mapped;
    }

    private static List<ClassInfo> hierarchy(ClassInfo mapped, IndexView index) {
        try {
            return ClassHierarchy.of(mapped, index);
        } catch (ClassHierarchy.InaccessibleException e) {
            throw error(mapped.name().toString(), e.getMessage());
        }
    }

    private static IllegalStateException error(String className, String reason) {
        return new IllegalStateException(
                "Cannot create a mapper for %s with objectMappers.forClass(): %s".formatted(className, reason));
    }

    private static Set<String> withRepositoryEntities(Set<String> callSites, RepositoryEntitiesBuildItem repositories) {
        var all = new LinkedHashSet<>(callSites);
        all.removeAll(PROJECTIONS_WITHOUT_MAPPER);
        all.addAll(repositories.entityByRepository().values());
        return all;
    }
}
