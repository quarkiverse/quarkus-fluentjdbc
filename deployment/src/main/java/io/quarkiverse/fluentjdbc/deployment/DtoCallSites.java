package io.quarkiverse.fluentjdbc.deployment;

import java.io.IOException;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.jboss.jandex.AnnotationTarget;
import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.DotName;
import org.jboss.jandex.IndexView;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicInterpreter;
import org.objectweb.asm.tree.analysis.BasicValue;

import io.quarkiverse.fluentjdbc.runtime.DtoParam;
import io.quarkus.deployment.util.IoUtil;

/**
 * Finds the classes that the application passes as a {@link DtoParam} argument, by looking in the bytecode at the static type
 * of that argument. A call is recognised by the name and the parameter types of the method that has the annotated parameter,
 * on the class that declares it or on a subclass of it, such as the repository of the application.
 */
final class DtoCallSites {

    private static final DotName DTO_PARAM = DotName.createSimple(DtoParam.class);
    private static final String OBJECT = "java/lang/Object";

    private DtoCallSites() {
    }

    /**
     * @param types the names of the static types of the {@link DtoParam} arguments
     * @param unresolved the methods with a call where the static type is not known to be one class (for example {@code Object},
     *        {@code null}, or a value that comes from different branches), or that cannot be analyzed
     */
    record Result(Set<String> types, Set<String> unresolved) {
    }

    static Result find(Collection<ClassInfo> applicationClasses, IndexView index, ClassLoader classLoader) {
        var dtoMethods = dtoMethods(index);
        var result = new Result(new TreeSet<>(), new TreeSet<>());
        if (dtoMethods.isEmpty()) {
            return result;
        }
        for (var applicationClass : applicationClasses) {
            var classNode = read(applicationClass, classLoader);
            for (var method : classNode.methods) {
                if (hasDtoCall(method, dtoMethods, index)) {
                    findInMethod(classNode, method, dtoMethods, index, result);
                }
            }
        }
        return result;
    }

    /**
     * @return the position of the {@link DtoParam} parameter, by the class that declares the method and by the name and the
     *         parameter types of the method
     */
    private static Map<DotName, Map<String, Integer>> dtoMethods(IndexView index) {
        var result = new HashMap<DotName, Map<String, Integer>>();
        for (var annotation : index.getAnnotations(DTO_PARAM)) {
            if (annotation.target().kind() == AnnotationTarget.Kind.METHOD_PARAMETER) {
                var parameter = annotation.target().asMethodParameter();
                var method = parameter.method();
                result.computeIfAbsent(method.declaringClass().name(), k -> new HashMap<>())
                        .put(key(method.name(), method.descriptor()), (int) parameter.position());
            }
        }
        return result;
    }

    private static String key(String name, String descriptor) {
        return name + descriptor.substring(0, descriptor.indexOf(')') + 1);
    }

    private static boolean hasDtoCall(MethodNode method, Map<DotName, Map<String, Integer>> dtoMethods, IndexView index) {
        for (var instruction : method.instructions) {
            if (dtoPosition(instruction, dtoMethods, index) >= 0) {
                return true;
            }
        }
        return false;
    }

    private static int dtoPosition(AbstractInsnNode instruction, Map<DotName, Map<String, Integer>> dtoMethods,
            IndexView index) {
        if (!(instruction instanceof MethodInsnNode call) || call.owner.startsWith("[")) {
            return -1;
        }
        var key = key(call.name, call.desc);
        for (var owner = index.getClassByName(
                DotName.createSimple(call.owner.replace('/', '.'))); owner != null; owner = owner.superName() == null ? null
                        : index.getClassByName(owner.superName())) {
            var methods = dtoMethods.get(owner.name());
            if (methods != null && methods.containsKey(key)) {
                return methods.get(key);
            }
        }
        return -1;
    }

    private static void findInMethod(ClassNode classNode, MethodNode method, Map<DotName, Map<String, Integer>> dtoMethods,
            IndexView index, Result result) {
        var analyzer = new Analyzer<>(new TypeInterpreter());
        try {
            var frames = analyzer.analyze(classNode.name, method);
            for (int i = 0; i < method.instructions.size(); i++) {
                var instruction = method.instructions.get(i);
                var frame = frames[i];
                var position = dtoPosition(instruction, dtoMethods, index);
                if (frame == null || position < 0) {
                    continue;
                }
                var argumentCount = Type.getArgumentTypes(((MethodInsnNode) instruction).desc).length;
                var dto = frame.getStack(frame.getStackSize() - argumentCount + position);
                if (dto.getType() != null && dto.getType().getSort() == Type.OBJECT
                        && !dto.getType().getInternalName().equals(OBJECT)) {
                    result.types().add(dto.getType().getClassName());
                } else {
                    result.unresolved().add(describe(classNode, method));
                }
            }
        } catch (AnalyzerException e) {
            result.unresolved().add(describe(classNode, method));
        }
    }

    private static String describe(ClassNode classNode, MethodNode method) {
        return classNode.name.replace('/', '.') + "." + method.name;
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

    /**
     * Keeps the class of a reference instead of just "a reference", so that the type of an argument is known. Values of
     * different types, {@code null} and {@link Object} are not tracked.
     */
    private static final class TypeInterpreter extends BasicInterpreter {

        TypeInterpreter() {
            super(Opcodes.ASM9);
        }

        @Override
        public BasicValue newValue(Type type) {
            if (type != null && type.getSort() == Type.OBJECT) {
                var name = type.getInternalName();
                if (!name.equals("null") && !name.equals(OBJECT)) {
                    return new BasicValue(type);
                }
            }
            return super.newValue(type);
        }
    }
}
