package io.quarkiverse.fluentjdbc.deployment;

import java.io.IOException;
import java.util.Collection;
import java.util.Set;
import java.util.TreeSet;

import org.codejargon.fluentjdbc.api.mapper.ObjectMappers;
import org.jboss.jandex.ClassInfo;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

import io.quarkus.deployment.util.IoUtil;

/**
 * Finds the classes that the application maps with a generated mapper, by looking in the bytecode for
 * {@code objectMappers.forClass(SomeClass.class)}.
 */
final class ObjectMapperCallSites {

    private static final String OBJECT_MAPPERS = Type.getInternalName(ObjectMappers.class);
    private static final String FOR_CLASS = "forClass";
    private static final String FOR_CLASS_DESCRIPTOR = "(Ljava/lang/Class;)Lorg/codejargon/fluentjdbc/api/query/Mapper;";

    private ObjectMapperCallSites() {
    }

    /**
     * @return the names of the classes of {@code objectMappers.forClass(X.class)}. A class that comes from a variable or
     *         method instead of a class literal is not found.
     */
    static Set<String> find(Collection<ClassInfo> applicationClasses, ClassLoader classLoader) {
        var classNames = new TreeSet<String>();
        for (var applicationClass : applicationClasses) {
            var classNode = read(applicationClass, classLoader);
            for (var method : classNode.methods) {
                for (var instruction : method.instructions) {
                    if (instruction instanceof MethodInsnNode call
                            && (call.getOpcode() == Opcodes.INVOKEVIRTUAL || call.getOpcode() == Opcodes.INVOKEINTERFACE)
                            && call.owner.equals(OBJECT_MAPPERS)
                            && call.name.equals(FOR_CLASS)
                            && call.desc.equals(FOR_CLASS_DESCRIPTOR)
                            && call.getPrevious() instanceof LdcInsnNode ldc
                            && ldc.cst instanceof Type type) {
                        classNames.add(type.getClassName());
                    }
                }
            }
        }
        return classNames;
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
