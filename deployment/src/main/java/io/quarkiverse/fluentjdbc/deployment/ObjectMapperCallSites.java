package io.quarkiverse.fluentjdbc.deployment;

import java.io.IOException;
import java.util.Collection;
import java.util.Set;
import java.util.TreeSet;

import org.codejargon.fluentjdbc.api.mapper.ObjectMappers;
import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.DotName;
import org.jboss.jandex.IndexView;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

import io.quarkiverse.fluentjdbc.runtime.repository.DynamicQuery;
import io.quarkiverse.fluentjdbc.runtime.repository.FluentRepository;
import io.quarkus.deployment.util.IoUtil;

/**
 * Finds the classes that the application maps with a generated mapper, by looking in the bytecode for
 * {@code objectMappers.forClass(SomeClass.class)} or a repository projection with a class literal.
 */
final class ObjectMapperCallSites {

    private static final String OBJECT_MAPPERS = Type.getInternalName(ObjectMappers.class);
    private static final String FOR_CLASS = "forClass";
    private static final String MAPPER = "mapper";
    private static final String SEARCH = "search";
    private static final String SEARCH_DESCRIPTOR = "(L%s;Ljava/lang/Class;)Ljava/util/List;"
            .formatted(Type.getInternalName(DynamicQuery.class));
    private static final String SEARCH_SORTED_DESCRIPTOR = "(L%s;L%s;Ljava/lang/Class;)Ljava/util/List;"
            .formatted(Type.getInternalName(DynamicQuery.class), "io/quarkiverse/fluentjdbc/runtime/repository/Sort");
    private static final Set<String> SEARCH_DESCRIPTORS = Set.of(
            SEARCH_DESCRIPTOR,
            SEARCH_SORTED_DESCRIPTOR,
            "(Ljava/util/List;Ljava/lang/Object;Ljava/lang/Class;)Ljava/util/List;",
            "(Ljava/util/List;Ljava/lang/Object;Lio/quarkiverse/fluentjdbc/runtime/repository/Sort;Ljava/lang/Class;)Ljava/util/List;",
            "(Ljava/util/List;Ljava/lang/Object;Lio/quarkiverse/fluentjdbc/runtime/repository/QueryOperator;"
                    + "Lio/quarkiverse/fluentjdbc/runtime/repository/Sort;Ljava/lang/Class;)Ljava/util/List;",
            "(Ljava/util/List;Ljava/lang/Object;Lio/quarkiverse/fluentjdbc/runtime/repository/Sort;"
                    + "Lio/quarkiverse/fluentjdbc/runtime/repository/Page;Ljava/lang/Class;)Lio/quarkiverse/fluentjdbc/runtime/repository/Slice;",
            "(Ljava/util/List;Ljava/lang/Object;Lio/quarkiverse/fluentjdbc/runtime/repository/QueryOperator;"
                    + "Lio/quarkiverse/fluentjdbc/runtime/repository/Sort;Lio/quarkiverse/fluentjdbc/runtime/repository/Page;Ljava/lang/Class;)"
                    + "Lio/quarkiverse/fluentjdbc/runtime/repository/Slice;",
            "(Lio/quarkiverse/fluentjdbc/runtime/repository/DynamicQuery;Lio/quarkiverse/fluentjdbc/runtime/repository/Sort;"
                    + "Lio/quarkiverse/fluentjdbc/runtime/repository/Page;Ljava/lang/Class;)Lio/quarkiverse/fluentjdbc/runtime/repository/Slice;");
    private static final String FOR_CLASS_DESCRIPTOR = "(Ljava/lang/Class;)Lorg/codejargon/fluentjdbc/api/query/Mapper;";
    private static final Set<String> FIND_DESCRIPTORS = Set.of(
            "(Ljava/lang/Object;Ljava/lang/Class;)Ljava/util/Optional;",
            "(Ljava/lang/Class;)Ljava/util/List;",
            "(Lio/quarkiverse/fluentjdbc/runtime/repository/Sort;Ljava/lang/Class;)Ljava/util/List;",
            "(Lio/quarkiverse/fluentjdbc/runtime/repository/Page;Ljava/lang/Class;)Lio/quarkiverse/fluentjdbc/runtime/repository/Slice;",
            "(Lio/quarkiverse/fluentjdbc/runtime/repository/Sort;Lio/quarkiverse/fluentjdbc/runtime/repository/Page;Ljava/lang/Class;)"
                    + "Lio/quarkiverse/fluentjdbc/runtime/repository/Slice;",
            "(Lio/quarkiverse/fluentjdbc/runtime/repository/Sort;ILjava/lang/Class;)Lio/quarkiverse/fluentjdbc/runtime/repository/Slice;",
            "(Lio/quarkiverse/fluentjdbc/runtime/repository/Sort;Ljava/util/Map;ILjava/lang/Class;)"
                    + "Lio/quarkiverse/fluentjdbc/runtime/repository/Slice;");
    private static final Set<String> FIND_NAMES = Set.of("findById", "findAll", "findAllKeyset", "findAllKeysetBefore");
    private static final DotName FLUENT_REPOSITORY = DotName.createSimple(FluentRepository.class);

    private ObjectMapperCallSites() {
    }

    /**
     * @return the names of the classes of {@code objectMappers.forClass(X.class)}. A class that comes from a variable or
     *         method instead of a class literal is not found.
     */
    static Set<String> find(Collection<ClassInfo> applicationClasses, IndexView index, ClassLoader classLoader) {
        var classNames = new TreeSet<String>();
        for (var applicationClass : applicationClasses) {
            var classNode = read(applicationClass, classLoader);
            for (var method : classNode.methods) {
                for (var instruction : method.instructions) {
                    if (instruction instanceof MethodInsnNode call
                            && (call.getOpcode() == Opcodes.INVOKEVIRTUAL || call.getOpcode() == Opcodes.INVOKEINTERFACE)
                            && isMapperCall(call, index)
                            && call.getPrevious() instanceof LdcInsnNode ldc
                            && ldc.cst instanceof Type type) {
                        classNames.add(type.getClassName());
                    }
                }
            }
        }
        return classNames;
    }

    /**
     * {@code objectMappers.forClass(X.class)}, {@code mapper(X.class)} or {@code repository.search(..., X.class)}.
     */
    private static boolean isMapperCall(MethodInsnNode call, IndexView index) {
        return call.owner.equals(OBJECT_MAPPERS) && call.name.equals(FOR_CLASS) && call.desc.equals(FOR_CLASS_DESCRIPTOR)
                || call.name.equals(MAPPER) && call.desc.equals(FOR_CLASS_DESCRIPTOR) && isRepository(call.owner, index)
                || call.name.equals(SEARCH)
                        && SEARCH_DESCRIPTORS.contains(call.desc)
                        && isRepository(call.owner, index)
                || FIND_NAMES.contains(call.name)
                        && FIND_DESCRIPTORS.contains(call.desc)
                        && isRepository(call.owner, index);
    }

    private static boolean isRepository(String owner, IndexView index) {
        var name = DotName.createSimple(owner.replace('/', '.'));
        while (name != null) {
            if (name.equals(FLUENT_REPOSITORY)) {
                return true;
            }
            var type = index.getClassByName(name);
            name = type == null ? null : type.superName();
        }
        return false;
    }

    private static ClassNode read(ClassInfo applicationClass, ClassLoader classLoader) {
        try {
            var classNode = new ClassNode();
            new ClassReader(IoUtil.readClassAsBytes(classLoader, applicationClass.name().toString())).accept(classNode,
                    ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return classNode;
        } catch (IOException e) {
            throw new IllegalStateException("Could not read " + applicationClass.name(), e);
        }
    }
}
