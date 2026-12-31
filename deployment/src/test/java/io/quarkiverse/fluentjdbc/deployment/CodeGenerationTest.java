package io.quarkiverse.fluentjdbc.deployment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Set;

import org.jboss.jandex.ArrayType;
import org.jboss.jandex.ClassType;
import org.jboss.jandex.DotName;
import org.jboss.jandex.Index;
import org.jboss.jandex.PrimitiveType;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Opcodes;

import io.quarkiverse.fluentjdbc.runtime.repository.DynamicQuery;
import io.quarkiverse.fluentjdbc.runtime.repository.FluentRepository;
import io.quarkiverse.fluentjdbc.runtime.repository.Page;
import io.quarkiverse.fluentjdbc.runtime.repository.QueryOperator;
import io.quarkiverse.fluentjdbc.runtime.repository.Sort;

class CodeGenerationTest {

    @Test
    void erasesEveryArrayDimensionIncludingNestedArrayTypes() {
        assertEquals("[[Ljava/lang/String;", MappedFields.erase(
                ArrayType.create(ClassType.create(DotName.createSimple(String.class)), 2)).descriptorString());
        assertEquals("[[[I", MappedFields.erase(
                ArrayType.create(ArrayType.create(PrimitiveType.INT, 2), 1)).descriptorString());
    }

    @Test
    void detectsRepositorySearchButNotUnrelatedSearch() throws Exception {
        var index = Index.of(CallSites.class, Unrelated.class, ParentRepository.class, ChildRepository.class,
                FluentRepository.class);
        var classes = List.of(index.getClassByName(DotName.createSimple(CallSites.class)));
        var found = ObjectMapperCallSites.find(classes, index, getClass().getClassLoader());

        assertEquals(Set.of(Result.class.getName(), OtherResult.class.getName(), FindResult.class.getName(),
                PageResult.class.getName(), KeysetResult.class.getName(), SearchPageResult.class.getName()), found);
    }

    @Test
    void opensOnlyMappedFieldsAndRetainsFinal() {
        var fields = new HashMap<String, Integer>();
        var methods = new HashMap<String, Integer>();
        var delegate = new ClassVisitor(Opcodes.ASM9) {
            @Override
            public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                fields.put(name, access);
                return null;
            }

            @Override
            public org.objectweb.asm.MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                    String[] exceptions) {
                methods.put(name, access);
                return null;
            }
        };
        var transformer = new FieldAccessTransformer(delegate, true, false);
        transformer.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL, "value", "I", null, null);
        transformer.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC | Opcodes.ACC_FINAL, "synthetic", "I", null, null);
        transformer.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "staticField", "I", null, null);
        transformer.visitMethod(Opcodes.ACC_PRIVATE, "<init>", "()V", null, null);

        assertTrue((fields.get("value") & Opcodes.ACC_FINAL) != 0);
        assertFalse((fields.get("value") & Opcodes.ACC_PRIVATE) != 0);
        assertEquals(Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC | Opcodes.ACC_FINAL, fields.get("synthetic"));
        assertEquals(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, fields.get("staticField"));
        assertEquals(Opcodes.ACC_PRIVATE, methods.get("<init>"));
    }

    static class CallSites {
        void calls(Unrelated unrelated, ChildRepository repository) {
            unrelated.search(new DynamicQuery(), FalsePositive.class);
            repository.search(new DynamicQuery(), Result.class);
            repository.search(List.of(), new Object(), OtherResult.class);
            repository.findById(1L, FindResult.class);
            repository.findAll(Sort.by("id"), Page.of(0, 1), PageResult.class);
            repository.findAllKeyset(Sort.by("id"), 1, KeysetResult.class);
            repository.search(List.of(), new Object(), QueryOperator.AND, Sort.by("id"),
                    Page.of(0, 1), SearchPageResult.class);
        }
    }

    static class Unrelated {
        <T> List<T> search(DynamicQuery query, Class<T> type) {
            return List.of();
        }
    }

    static class ParentRepository extends FluentRepository<Result, Long> {
        ParentRepository() {
            super("items", "id");
        }
    }

    static class ChildRepository extends ParentRepository {
    }

    record Result(Long id) {
    }

    record OtherResult(Long id) {
    }

    record FalsePositive(Long id) {
    }

    record FindResult(Long id) {
    }

    record PageResult(Long id) {
    }

    record KeysetResult(Long id) {
    }

    record SearchPageResult(Long id) {
    }
}
