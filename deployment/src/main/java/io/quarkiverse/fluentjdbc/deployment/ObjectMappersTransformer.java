package io.quarkiverse.fluentjdbc.deployment;

import org.codejargon.fluentjdbc.api.mapper.ObjectMappers;
import org.codejargon.fluentjdbc.api.query.Mapper;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import io.quarkiverse.fluentjdbc.runtime.GeneratedMappers;

/**
 * Replaces the body of {@code ObjectMappers.forClass(Class)}, which maps with reflection, by:
 *
 * <pre>
 * return GeneratedMappers.forClass(this.mappers, this.extractors, this.converter, clazz);
 * </pre>
 */
final class ObjectMappersTransformer extends ClassVisitor {

    static final String CLASS_NAME = ObjectMappers.class.getName();

    private static final String OBJECT_MAPPERS = Type.getInternalName(ObjectMappers.class);
    private static final String MAP = "Ljava/util/Map;";
    private static final String FUNCTION = "Ljava/util/function/Function;";
    private static final String FOR_CLASS = "forClass";
    private static final String FOR_CLASS_DESCRIPTOR = Type.getMethodDescriptor(Type.getType(Mapper.class),
            Type.getType(Class.class));

    ObjectMappersTransformer(String className, ClassVisitor delegate) {
        super(Opcodes.ASM9, delegate);
    }

    @Override
    public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
        var visitor = super.visitMethod(access, name, descriptor, signature, exceptions);
        if (!name.equals(FOR_CLASS) || !descriptor.equals(FOR_CLASS_DESCRIPTOR)) {
            return visitor;
        }
        visitor.visitCode();
        visitor.visitVarInsn(Opcodes.ALOAD, 0);
        visitor.visitFieldInsn(Opcodes.GETFIELD, OBJECT_MAPPERS, "mappers", MAP);
        visitor.visitVarInsn(Opcodes.ALOAD, 0);
        visitor.visitFieldInsn(Opcodes.GETFIELD, OBJECT_MAPPERS, "extractors", MAP);
        visitor.visitVarInsn(Opcodes.ALOAD, 0);
        visitor.visitFieldInsn(Opcodes.GETFIELD, OBJECT_MAPPERS, "converter", FUNCTION);
        visitor.visitVarInsn(Opcodes.ALOAD, 1);
        visitor.visitMethodInsn(Opcodes.INVOKESTATIC, Type.getInternalName(GeneratedMappers.class), "forClass",
                "(" + MAP + MAP + FUNCTION + "Ljava/lang/Class;)" + Type.getDescriptor(Mapper.class), false);
        visitor.visitInsn(Opcodes.ARETURN);
        visitor.visitMaxs(4, 2);
        visitor.visitEnd();
        // the original body is dropped
        return null;
    }
}
