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

import io.quarkiverse.fluentjdbc.runtime.DtoReaderRecorder;
import io.quarkiverse.fluentjdbc.runtime.GeneratedDtoReader;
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
import io.vertx.core.json.JsonObject;

/**
 * Generates a reader for every class that is passed to a {@code @DtoParam} parameter in the application, and
 * registers it during static initialization, so that the fields of the dto are read without reflection. A {@link Map} or a
 * {@link JsonObject} needs no reader. The build fails for an argument whose static type is unknown (for example
 * {@code Object}) and for a class that cannot be read by a generated class.
 */
public class DtoReaderProcessor {

    @BuildStep
    void generateAndRegisterDtoReaders(ApplicationIndexBuildItem applicationIndex,
            CombinedIndexBuildItem combinedIndex,
            BuildProducer<GeneratedClassBuildItem> generatedClasses,
            BuildProducer<GeneratedResourceBuildItem> generatedResources,
            BuildProducer<GeneratedServiceProviderBuildItem> generatedServiceProviders,
            BuildProducer<ConstantBootstrapBuildItem> constantBootstraps,
            BuildProducer<BytecodeTransformerBuildItem> transformers,
            RepositoryEntitiesBuildItem repositories,
            ServiceRegistrar services) {

        var classLoader = Thread.currentThread().getContextClassLoader();
        var generator = new DtoReaderGenerator(Gizmo.create(new GeneratedClassGizmo2Adaptor(generatedClasses,
                generatedResources, generatedServiceProviders, constantBootstraps, true)));
        var index = combinedIndex.getIndex();
        var samePackageByClass = new LinkedHashMap<String, Boolean>();

        var callSites = DtoCallSites.find(applicationIndex.getIndex().getKnownClasses(), index, classLoader);
        if (!callSites.unresolved().isEmpty()) {
            throw new IllegalStateException(
                    ("The static type of a DtoParam argument is not known in %s. Pass a record or a class "
                            + "with its concrete type, a Map or a JsonObject, not Object or a generic type.")
                            .formatted(String.join(", ", callSites.unresolved())));
        }

        for (var className : withRepositoryEntities(callSites.types(), repositories)) {
            if (isMapOrJsonObject(className, classLoader)) {
                continue;
            }
            var dto = index.getClassByName(DotName.createSimple(className));
            if (dto == null) {
                throw unreadable(className, "it is not in the index of the application or of its dependencies");
            }
            if (!readable(dto, index)) {
                throw unreadable(className, "it is an interface, abstract class, enum, annotation or private class");
            }
            if (dto.isRecord()) {
                generator.generateRecordReader(dto);
            } else {
                var hierarchy = hierarchy(dto, index);
                if (hierarchy == null) {
                    throw unreadable(className, "its hierarchy has a class that is not accessible or not indexed");
                }
                generator.generateClassReader(hierarchy);
                for (var type : hierarchy) {
                    samePackageByClass.merge(type.name().toString(), type == dto || ClassHierarchy.samePackage(type, dto),
                            Boolean::logicalAnd);
                }
            }
            // Service captures emit ConstantDesc values as JVM constants, constructing the reader without reflection.
            Object reader = DynamicConstantDesc.ofNamed(BSM_INVOKE, DEFAULT_NAME,
                    ClassDesc.of(GeneratedDtoReader.class.getName()),
                    MethodHandleDesc.ofConstructor(ClassDesc.of(DtoReaderGenerator.readerName(className))));
            services.forService(List.of("io.quarkiverse.fluentjdbc.dtoreader", className))
                    .atPhase(Phase.STATIC_INIT)
                    .before(ArcContainer.class)
                    .onStart(context -> DtoReaderRecorder.register((GeneratedDtoReader<?>) reader, context));
        }

        samePackageByClass.forEach((name, samePackage) -> transformers.produce(new BytecodeTransformerBuildItem(name,
                (className, visitor) -> new FieldAccessTransformer(visitor, samePackage, false))));
    }

    private static boolean readable(ClassInfo dto, IndexView index) {
        if (dto.isRecord()) {
            return !ClassHierarchy.isPrivate(dto, index);
        }
        // The class of the value at runtime is what selects the reader, so an abstract static type cannot be read.
        return !(dto.isInterface() || dto.isEnum() || dto.isAnnotation() || Modifier.isAbstract(dto.flags()))
                && !ClassHierarchy.isPrivate(dto, index);
    }

    private static boolean isMapOrJsonObject(String className, ClassLoader classLoader) {
        try {
            var type = Class.forName(className, false, classLoader);
            return Map.class.isAssignableFrom(type) || JsonObject.class.isAssignableFrom(type);
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    private static IllegalStateException unreadable(String className, String reason) {
        return new IllegalStateException(
                "Cannot generate a reader for %s because %s. Use a record or a concrete class, a Map or a JsonObject."
                        .formatted(className, reason));
    }

    private static List<ClassInfo> hierarchy(ClassInfo dto, IndexView index) {
        try {
            return ClassHierarchy.of(dto, index);
        } catch (ClassHierarchy.InaccessibleException e) {
            return null;
        }
    }

    private static Set<String> withRepositoryEntities(Set<String> callSites, RepositoryEntitiesBuildItem repositories) {
        var all = new LinkedHashSet<>(callSites);
        all.addAll(repositories.entityByRepository().values());
        return all;
    }
}
