package io.quarkiverse.fluentjdbc.runtime;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

/**
 * Compares turning a record into a parameter map with the reader that the extension generates at build time against
 * reflective alternatives. It lives in the package of {@link DtoParams} to reach the package-private registry.
 * <p>
 * See {@code benchmarks/README.md} for how to run it.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(2)
public class DtoParamsBenchmark {

    record Fruit(String name, String type, BigDecimal calories, BigDecimal carbohydrates, BigDecimal fiber, BigDecimal sugars,
            BigDecimal fat, BigDecimal protein) {
    }

    /**
     * Does what a generated reader does: plain accessor calls.
     */
    static class FruitReader implements GeneratedDtoReader<Fruit> {

        @Override
        public Class<Fruit> type() {
            return Fruit.class;
        }

        @Override
        public String[] fieldNames() {
            return new String[] { "name", "type", "calories", "carbohydrates", "fiber", "sugars", "fat", "protein" };
        }

        @Override
        public Object[] values(Fruit dto) {
            return new Object[] { dto.name(), dto.type(), dto.calories(), dto.carbohydrates(), dto.fiber(), dto.sugars(),
                    dto.fat(),
                    dto.protein() };
        }
    }

    Fruit fruit;
    String[] names;
    Method[] accessors;
    MethodHandle[] handles;

    @Setup
    public void setup() throws Exception {
        this.fruit = new Fruit("apple", "pome", BigDecimal.valueOf(52), BigDecimal.valueOf(14), BigDecimal.valueOf(2),
                BigDecimal.valueOf(10),
                BigDecimal.valueOf(0.2), BigDecimal.valueOf(0.3));
        DtoReaderRegistry.register(Fruit.class, new FruitReader());

        RecordComponent[] components = Fruit.class.getRecordComponents();
        this.names = new String[components.length];
        this.accessors = new Method[components.length];
        this.handles = new MethodHandle[components.length];
        var lookup = MethodHandles.lookup();
        for (int i = 0; i < components.length; i++) {
            this.names[i] = components[i].getName();
            this.accessors[i] = components[i].getAccessor();
            this.accessors[i].setAccessible(true);
            this.handles[i] = lookup.unreflect(this.accessors[i]);
        }
    }

    @Benchmark
    public Map<String, Object> generatedReader() {
        return DtoParams.toMap(this.fruit);
    }

    @Benchmark
    public Map<String, Object> reflectionUncached() throws Exception {
        var result = new LinkedHashMap<String, Object>();
        for (var component : this.fruit.getClass().getRecordComponents()) {
            var accessor = component.getAccessor();
            accessor.setAccessible(true);
            result.put(component.getName(), DtoParams.toParameter(accessor.invoke(this.fruit)));
        }
        return result;
    }

    @Benchmark
    public Map<String, Object> reflectionCached() throws Exception {
        var result = new LinkedHashMap<String, Object>();
        for (int i = 0; i < this.names.length; i++) {
            result.put(this.names[i], DtoParams.toParameter(this.accessors[i].invoke(this.fruit)));
        }
        return result;
    }

    @Benchmark
    public Map<String, Object> methodHandlesCached() throws Throwable {
        var result = new LinkedHashMap<String, Object>();
        for (int i = 0; i < this.names.length; i++) {
            result.put(this.names[i], DtoParams.toParameter(this.handles[i].invoke(this.fruit)));
        }
        return result;
    }
}
