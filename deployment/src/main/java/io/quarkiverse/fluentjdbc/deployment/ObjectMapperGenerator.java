package io.quarkiverse.fluentjdbc.deployment;

import java.lang.constant.ClassDesc;
import java.lang.constant.ConstantDescs;
import java.lang.constant.MethodTypeDesc;
import java.lang.reflect.Modifier;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.DotName;
import org.jboss.jandex.Type;

import io.quarkiverse.fluentjdbc.runtime.GeneratedMapper;
import io.quarkiverse.fluentjdbc.runtime.MapperSupport;
import io.quarkus.gizmo2.Const;
import io.quarkus.gizmo2.Expr;
import io.quarkus.gizmo2.Gizmo;
import io.quarkus.gizmo2.ParamVar;
import io.quarkus.gizmo2.creator.BlockCreator;
import io.quarkus.gizmo2.desc.ConstructorDesc;
import io.quarkus.gizmo2.desc.FieldDesc;
import io.quarkus.gizmo2.desc.MethodDesc;

/**
 * Generates a {@link GeneratedMapper} for a class: for a record it reads the value of each component and passes the values
 * to the canonical constructor, for any other class it calls the no-arg constructor and sets the fields directly (see
 * {@link FieldAccessTransformer}).
 */
final class ObjectMapperGenerator {

    private static final DotName OPTIONAL = DotName.createSimple(Optional.class);

    /**
     * @param owner the class that declares the field
     * @param optionalType the type argument if the field is an {@link Optional}, otherwise null
     */
    private record MappedField(ClassDesc owner, String name, ClassDesc type, ClassDesc optionalType) {
    }

    private final Gizmo gizmo;

    ObjectMapperGenerator(Gizmo gizmo) {
        this.gizmo = gizmo;
    }

    static String mapperName(String className) {
        return className + "$$FluentJdbcMapper";
    }

    /**
     * @param hierarchy the class and its superclasses, up to but excluding {@link Object}. The fields of the superclass come
     *        last, so that they win from a field of the subclass with the same name, just like in FluentJdbc.
     */
    void generateClassMapper(List<ClassInfo> hierarchy) {
        var className = hierarchy.getFirst().name().toString();
        var type = ClassDesc.of(className);
        var fields = new ArrayList<MappedField>();
        for (var declaringClass : hierarchy) {
            var owner = ClassDesc.of(declaringClass.name().toString());
            for (var field : declaringClass.fields()) {
                if (!Modifier.isStatic(field.flags()) && !field.isSynthetic()) {
                    fields.add(mappedField(owner, field.name(), field.type()));
                }
            }
        }

        generate(className, type, fields, (bc, rs, columns, extractors) -> {
            var instance = bc.localVar("instance", bc.new_(ConstructorDesc.of(type)));
            for (int i = 0; i < fields.size(); i++) {
                var field = fields.get(i);
                var column = bc.localVar("column" + i, bc.get(columns.elem(i)));
                bc.if_(bc.gt(column, 0), found -> {
                    var value = found.localVar("value", read(found, rs, column, extractors, field));
                    found.set(instance.field(FieldDesc.of(field.owner(), field.name(), field.type())), value);
                });
            }
            bc.return_(instance);
        });
    }

    void generateRecordMapper(ClassInfo record) {
        var className = record.name().toString();
        var type = ClassDesc.of(className);
        var fields = record.recordComponentsInDeclarationOrder().stream()
                .map(component -> mappedField(type, component.name(), component.type()))
                .toList();
        var constructor = ConstructorDesc.of(type,
                MethodTypeDesc.of(ConstantDescs.CD_void, fields.stream().map(MappedField::type).toList()));

        generate(className, type, fields, (bc, rs, columns, extractors) -> {
            var values = new ArrayList<Expr>();
            for (int i = 0; i < fields.size(); i++) {
                var column = bc.localVar("column" + i, bc.get(columns.elem(i)));
                values.add(bc.localVar("value" + i, read(bc, rs, column, extractors, fields.get(i))));
            }
            bc.return_(bc.new_(constructor, values));
        });
    }

    private void generate(String className, ClassDesc type, List<MappedField> fields, Body body) {
        this.gizmo.class_(mapperName(className), cc -> {
            cc.implements_(GeneratedMapper.class);
            cc.defaultConstructor();

            cc.method("type", mc -> {
                mc.returning(Class.class);
                mc.body(bc -> bc.return_(Const.of(type)));
            });

            cc.method("fieldNames", mc -> {
                mc.returning(String[].class);
                mc.body(bc -> bc.return_(
                        bc.newArray(String.class, fields.stream().map(field -> (Expr) Const.of(field.name())).toList())));
            });

            cc.method("create", mc -> {
                mc.returning(Object.class);
                var rs = mc.parameter("rs", ResultSet.class);
                var columns = mc.parameter("columns", int[].class);
                var extractors = mc.parameter("extractors", Map.class);
                mc.body(bc -> body.build(bc, rs, columns, extractors));
            });
        });
    }

    private static Expr read(BlockCreator bc, ParamVar rs, Expr column, ParamVar extractors, MappedField field) {
        if (field.optionalType() != null) {
            return bc.invokeStatic(
                    MethodDesc.of(MapperSupport.class, "readOptional", Optional.class, ResultSet.class, int.class, Class.class,
                            Map.class),
                    rs, column, Const.of(field.optionalType()), extractors);
        }
        var value = bc.localVar("raw", bc.invokeStatic(
                MethodDesc.of(MapperSupport.class, "read", Object.class, ResultSet.class, int.class, Class.class, Map.class),
                rs, column, Const.of(field.type()), extractors));
        if (field.type().isPrimitive()) {
            var boxed = bc.localVar("boxed", bc.cast(value, boxed(field.type())));
            return bc.unbox(boxed);
        }
        return bc.cast(value, field.type());
    }

    private static MappedField mappedField(ClassDesc owner, String name, Type type) {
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
    private static ClassDesc erase(Type type) {
        return switch (type.kind()) {
            case PRIMITIVE -> primitive(type.name().toString());
            case ARRAY -> erase(type.asArrayType().constituent()).arrayType();
            case TYPE_VARIABLE -> type.asTypeVariable().bounds().isEmpty() ? ConstantDescs.CD_Object
                    : erase(type.asTypeVariable().bounds().getFirst());
            case TYPE_VARIABLE_REFERENCE -> erase(type.asTypeVariableReference().follow());
            case CLASS, PARAMETERIZED_TYPE -> ClassDesc.of(type.name().toString());
            default -> ConstantDescs.CD_Object;
        };
    }

    private static ClassDesc primitive(String name) {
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

    private static ClassDesc boxed(ClassDesc primitive) {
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

    @FunctionalInterface
    private interface Body {

        void build(BlockCreator bc, ParamVar rs, ParamVar columns, ParamVar extractors);
    }
}
