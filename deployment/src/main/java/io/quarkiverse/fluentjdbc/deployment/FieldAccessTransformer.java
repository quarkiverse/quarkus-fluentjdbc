package io.quarkiverse.fluentjdbc.deployment;

import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Opens the instance fields and the no-arg constructor of a mapped class, so that the generated mapper can create the class
 * and set its fields directly, without reflection. A private field (or constructor) of the class itself becomes
 * package-private (the mapper is in the same package), a non-public field of a superclass in another package becomes public.
 * Members that are already accessible are left as they are; final and synthetic fields retain their modifiers.
 */
final class FieldAccessTransformer extends ClassVisitor {

    private final boolean samePackageAsMapper;
    private final boolean openConstructor;

    /**
     * @param samePackageAsMapper whether the class is in the package of the generated mapper
     * @param openConstructor whether the no-arg constructor is used by the mapper, which is only so for the mapped class itself
     */
    FieldAccessTransformer(ClassVisitor delegate, boolean samePackageAsMapper, boolean openConstructor) {
        super(Opcodes.ASM9, delegate);
        this.samePackageAsMapper = samePackageAsMapper;
        this.openConstructor = openConstructor;
    }

    @Override
    public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
        if ((access & (Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC)) != 0) {
            return super.visitField(access, name, descriptor, signature, value);
        }
        return super.visitField(open(access), name, descriptor, signature, value);
    }

    @Override
    public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
        if (this.openConstructor && name.equals("<init>") && descriptor.equals("()V")) {
            return super.visitMethod(open(access), name, descriptor, signature, exceptions);
        }
        return super.visitMethod(access, name, descriptor, signature, exceptions);
    }

    private int open(int access) {
        if ((access & Opcodes.ACC_PUBLIC) != 0) {
            return access;
        }
        var withoutAccess = access & ~(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED);
        if (this.samePackageAsMapper) {
            return (access & Opcodes.ACC_PRIVATE) != 0 ? withoutAccess : access;
        }
        return withoutAccess | Opcodes.ACC_PUBLIC;
    }
}
