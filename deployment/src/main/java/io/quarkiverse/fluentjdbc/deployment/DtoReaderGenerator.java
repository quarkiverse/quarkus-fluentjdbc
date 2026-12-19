package io.quarkiverse.fluentjdbc.deployment;

import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;
import java.util.List;

import org.jboss.jandex.ClassInfo;

import io.quarkiverse.fluentjdbc.deployment.MappedFields.MappedField;
import io.quarkiverse.fluentjdbc.runtime.GeneratedDtoReader;
import io.quarkus.gizmo2.Const;
import io.quarkus.gizmo2.Expr;
import io.quarkus.gizmo2.Gizmo;
import io.quarkus.gizmo2.creator.BlockCreator;
import io.quarkus.gizmo2.desc.ClassMethodDesc;
import io.quarkus.gizmo2.desc.FieldDesc;

/**
 * Generates a {@link GeneratedDtoReader} for a class: for a record it calls the accessor of each component, for any other
 * class it reads the fields directly (see {@link FieldAccessTransformer}).
 */
final class DtoReaderGenerator {

    private final Gizmo gizmo;

    DtoReaderGenerator(Gizmo gizmo) {
        this.gizmo = gizmo;
    }

    static String readerName(String className) {
        return className + "$$FluentJdbcDtoReader";
    }

    /**
     * @param hierarchy the class and its superclasses, up to but excluding {@link Object}. The fields of the superclass come
     *        last.
     *        The reader lists the fields of the superclass first.
     */
    void generateClassReader(List<ClassInfo> hierarchy) {
        var className = hierarchy.getFirst().name().toString();
        generate(className, MappedFields.ofHierarchy(hierarchy.reversed()),
                (bc, dto, field) -> bc.get(dto.field(FieldDesc.of(field.owner(), field.name(), field.type()))));
    }

    void generateRecordReader(ClassInfo record) {
        var className = record.name().toString();
        var type = ClassDesc.of(className);
        generate(className, MappedFields.ofRecord(record),
                (bc, dto, field) -> bc.invokeVirtual(
                        ClassMethodDesc.of(type, field.name(), MethodTypeDesc.of(field.type())), dto));
    }

    private void generate(String className, List<MappedField> fields, FieldReader reader) {
        var type = ClassDesc.of(className);
        this.gizmo.class_(readerName(className), cc -> {
            cc.implements_(GeneratedDtoReader.class);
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

            cc.method("values", mc -> {
                mc.returning(Object[].class);
                var param = mc.parameter("dto", Object.class);
                mc.body(bc -> {
                    var dto = bc.localVar("typed", bc.cast(param, type));
                    var values = fields.stream().map(field -> {
                        var value = reader.read(bc, dto, field);
                        return field.type().isPrimitive() ? bc.box(value) : value;
                    }).toList();
                    bc.return_(bc.newArray(Object.class, values));
                });
            });
        });
    }

    @FunctionalInterface
    private interface FieldReader {

        Expr read(BlockCreator bc, Expr dto, MappedField field);
    }
}
