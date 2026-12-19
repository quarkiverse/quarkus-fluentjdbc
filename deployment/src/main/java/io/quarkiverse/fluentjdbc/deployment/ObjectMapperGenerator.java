package io.quarkiverse.fluentjdbc.deployment;

import java.lang.constant.ClassDesc;
import java.lang.constant.ConstantDescs;
import java.lang.constant.MethodTypeDesc;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.jboss.jandex.ClassInfo;

import io.quarkiverse.fluentjdbc.deployment.MappedFields.MappedField;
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
        var fields = MappedFields.ofHierarchy(hierarchy);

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
        var fields = MappedFields.ofRecord(record);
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

            cc.method("readFields", mc -> {
                mc.returning(Object[].class);
                var rs = mc.parameter("rs", ResultSet.class);
                var columns = mc.parameter("columns", int[].class);
                var extractors = mc.parameter("extractors", Map.class);
                mc.body(bc -> {
                    var values = new ArrayList<Expr>();
                    for (int i = 0; i < fields.size(); i++) {
                        var field = fields.get(i);
                        var column = bc.localVar("column" + i, bc.get(columns.elem(i)));
                        var value = read(bc, rs, column, extractors, field);
                        values.add(field.type().isPrimitive() ? bc.box(value) : value);
                    }
                    bc.return_(bc.newArray(Object.class, values));
                });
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
            var boxed = bc.localVar("boxed", bc.cast(value, MappedFields.boxed(field.type())));
            return bc.unbox(boxed);
        }
        return bc.cast(value, field.type());
    }

    @FunctionalInterface
    private interface Body {

        void build(BlockCreator bc, ParamVar rs, ParamVar columns, ParamVar extractors);
    }
}
