package io.quarkiverse.fluentjdbc.deployment;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.DotName;
import org.jboss.jandex.IndexView;

/**
 * Checks on classes that the generated code has to access.
 */
final class ClassHierarchy {

    private static final DotName OBJECT = DotName.createSimple(Object.class);

    /**
     * Thrown when generated code cannot access a class. Its message is the reason.
     */
    static final class InaccessibleException extends RuntimeException {

        InaccessibleException(String reason) {
            super(reason);
        }
    }

    private ClassHierarchy() {
    }

    /**
     * The class and its superclasses, up to but excluding {@link Object}.
     *
     * @throws InaccessibleException if a superclass cannot be accessed
     */
    static List<ClassInfo> of(ClassInfo mapped, IndexView index) {
        var hierarchy = new ArrayList<ClassInfo>();
        for (var type = mapped; type != null && !type.name().equals(OBJECT); type = index.getClassByName(type.superName())) {
            if (type != mapped && !samePackage(type, mapped) && !Modifier.isPublic(type.flags())) {
                throw new InaccessibleException(
                        "its superclass %s is not public, so its fields cannot be accessed by the generated class"
                                .formatted(type.name()));
            }
            hierarchy.add(type);
            if (index.getClassByName(type.superName()) == null && !type.superName().equals(OBJECT)) {
                throw new InaccessibleException("its superclass %s is not in the Quarkus index".formatted(type.superName()));
            }
        }
        return hierarchy;
    }

    static boolean samePackage(ClassInfo first, ClassInfo second) {
        return first.name().packagePrefix() == null ? second.name().packagePrefix() == null
                : first.name().packagePrefix().equals(second.name().packagePrefix());
    }

    static boolean isPrivate(ClassInfo type, IndexView index) {
        for (var current = type; current != null; current = current.enclosingClass() == null ? null
                : index.getClassByName(current.enclosingClass())) {
            if (Modifier.isPrivate(current.flags())) {
                return true;
            }
        }
        return false;
    }
}
