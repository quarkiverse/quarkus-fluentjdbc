package io.quarkiverse.fluentjdbc.deployment;

import java.lang.constant.ClassDesc;
import java.lang.constant.ConstantDescs;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.DotName;
import org.jboss.jandex.Type;

/**
 * The fields of a class as the generated code sees them, shared by the generators of mappers and DTO readers.
 */
final class MappedFields {

    private static final DotName OPTIONAL = DotName.createSimple(Optional.class);

    /**
     * @param owner the class that declares the field
     * @param optionalType the type argument if the field is an {@link Optional}, otherwise null
     */
    record MappedField(ClassDesc owner, String name, ClassDesc type, ClassDesc optionalType) {
    }

    private MappedFields() {
    }

    /**
     * @param hierarchy the class and its superclasses, up to but excluding {@link Object}. The fields of the superclass come
     *        last.
     * @return the non-static fields
     */
    static List<MappedField> ofHierarchy(List<ClassInfo> hierarchy) {
        var fields = new ArrayList<MappedField>();
        for (var declaringClass : hierarchy) {
            var owner = ClassDesc.of(declaringClass.name().toString());
            for (var field : declaringClass.unsortedFields()) {
                if (!Modifier.isStatic(field.flags()) && !field.isSynthetic()) {
                    fields.add(mappedField(owner, field.name(), field.type()));
                }
            }
        }
        return fields;
    }

    static List<MappedField> ofRecord(ClassInfo record) {
        var type = ClassDesc.of(record.name().toString());
        return record.recordComponentsInDeclarationOrder().stream()
                .map(component -> mappedField(type, component.name(), component.type()))
                .toList();
    }

    static MappedField mappedField(ClassDesc owner, String name, Type type) {
        ClassDesc optionalType = null;
        if (type.name().equals(OPTIONAL)) {
            optionalType = type.kind() == Type.Kind.PARAMETERIZED_TYPE
                    ? erase(type.asParameterizedType().arguments().getFirst())
                    : ConstantDescs.CD_Object;
        }
        return new MappedField(owner, name, erase(type), optionalType);
    }

    /**
     * The JVM type of a Java type: type arguments are dropped and a type variable becomes its first bound.
     */
    static ClassDesc erase(Type type) {
        return switch (type.kind()) {
            case PRIMITIVE -> primitive(type.name().toString());
            case ARRAY -> erase(type.asArrayType().constituent()).arrayType(type.asArrayType().dimensions());
            case TYPE_VARIABLE -> type.asTypeVariable().bounds().isEmpty() ? ConstantDescs.CD_Object
                    : erase(type.asTypeVariable().bounds().getFirst());
            case TYPE_VARIABLE_REFERENCE -> erase(type.asTypeVariableReference().follow());
            case CLASS, PARAMETERIZED_TYPE -> ClassDesc.of(type.name().toString());
            default -> ConstantDescs.CD_Object;
        };
    }

    static ClassDesc primitive(String name) {
        return switch (name) {
            case "boolean" -> ConstantDescs.CD_boolean;
            case "byte" -> ConstantDescs.CD_byte;
            case "short" -> ConstantDescs.CD_short;
            case "char" -> ConstantDescs.CD_char;
            case "int" -> ConstantDescs.CD_int;
            case "long" -> ConstantDescs.CD_long;
            case "float" -> ConstantDescs.CD_float;
            default -> ConstantDescs.CD_double;
        };
    }

    static ClassDesc boxed(ClassDesc primitive) {
        return switch (primitive.descriptorString()) {
            case "Z" -> ConstantDescs.CD_Boolean;
            case "B" -> ConstantDescs.CD_Byte;
            case "S" -> ConstantDescs.CD_Short;
            case "C" -> ConstantDescs.CD_Character;
            case "I" -> ConstantDescs.CD_Integer;
            case "J" -> ConstantDescs.CD_Long;
            case "F" -> ConstantDescs.CD_Float;
            default -> ConstantDescs.CD_Double;
        };
    }
}
