package io.quarkiverse.fluentjdbc.runtime.repository;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;

import io.quarkiverse.fluentjdbc.runtime.DtoParams;

/**
 * Keyset paging for a repository: reads a page of rows after or before a key, with an index lookup instead of reading
 * and skipping all previous rows.
 */
final class KeysetPager<T> {

    private final FluentRepository<T, ?> repository;

    KeysetPager(FluentRepository<T, ?> repository) {
        this.repository = repository;
    }

    Slice<T> read(Sort sort, Map<String, Object> key, boolean backward, int size) {
        var metadata = repository.metadata();
        var plan = plan(sort, key, backward, size);
        var params = new ArrayList<Object>();
        var items = repository.query().select(sql(metadata.columnList, plan, params))
                .params(params)
                .maxRows((long) size + 1)
                .listResult(repository.mapper());
        return slice(items, plan, Function.identity(), (row, property) -> metadata.values(row).get(property));
    }

    <R> Slice<R> read(Sort sort, Map<String, Object> key, boolean backward, int size, Class<R> type) {
        var metadata = repository.metadata();
        var plan = plan(sort, key, backward, size);
        var projection = repository.projection(type);
        var selected = new LinkedHashSet<>(projection.columnNames());
        selected.addAll(plan.keyColumns());
        var selectedColumns = List.copyOf(selected);
        var entityMapper = repository.generatedMapper(metadata.entity);
        var entityNames = List.of(entityMapper.fieldNames());
        var indexes = new int[entityNames.size()];
        for (int i = 0; i < plan.order().orders().size(); i++) {
            var property = plan.order().orders().get(i).property();
            var index = entityNames.indexOf(property);
            if (index < 0) {
                throw new IllegalStateException("No mapper field for keyset property " + property);
            }
            indexes[index] = selectedColumns.indexOf(plan.keyColumns().get(i)) + 1;
        }
        var params = new ArrayList<Object>();
        var rows = repository.query().select(sql(String.join(", ", selectedColumns), plan, params))
                .params(params)
                .maxRows((long) size + 1)
                .listResult(rs -> new KeysetRow<>(projection.mapper().map(rs), entityMapper.readFields(rs, indexes)));
        return slice(rows, plan, KeysetRow::value, (row, property) -> row.keys()[entityNames.indexOf(property)]);
    }

    /**
     * @param order the key, by property
     * @param queryOrder the order of the query, which is the reverse of {@code order} when reading backwards
     */
    private record Plan(Sort order, Sort queryOrder, List<String> keyColumns, Map<String, Object> key, boolean backward,
            int size) {
    }

    private record KeysetRow<R>(R value, Object[] keys) {
    }

    private Plan plan(Sort sort, Map<String, Object> key, boolean backward, int size) {
        if (backward && key == null) {
            throw new IllegalArgumentException("the key must not be null");
        }
        var metadata = repository.metadata();
        var order = new Sort(sort.orders().stream()
                .map(o -> new Sort.Order(metadata.property(o.property()), o.ascending()))
                .toList());
        if (size < 1) {
            throw new IllegalArgumentException("size must be at least 1");
        }
        if (!order.isSorted()) {
            throw new IllegalArgumentException("keyset paging needs at least one key property");
        }
        var keyColumns = order.orders().stream().map(o -> metadata.column(o.property())).toList();
        return new Plan(order, backward ? reversed(order) : order, keyColumns, key, backward, size);
    }

    private Sort reversed(Sort order) {
        return new Sort(order.orders().stream().map(o -> new Sort.Order(o.property(), !o.ascending())).toList());
    }

    private String sql(String selectedColumns, Plan plan, List<Object> params) {
        var sql = new StringBuilder("select ").append(selectedColumns).append(" from ").append(repository.table());
        if (plan.key() != null) {
            sql.append(" where ");
            appendAfter(sql, params, plan);
        }
        return sql.append(repository.metadata().orderBy(plan.queryOrder())).toString();
    }

    /**
     * Builds {@code (a > ?) or (a = ? and b > ?) ...}, which every database understands, unlike a row value comparison.
     */
    private void appendAfter(StringBuilder sql, List<Object> params, Plan plan) {
        var orders = plan.queryOrder().orders();
        var columns = plan.keyColumns();
        var after = plan.key();
        for (var o : orders) {
            if (after.get(o.property()) == null) {
                throw new IllegalArgumentException("the key has no value for %s".formatted(o.property()));
            }
        }
        for (int i = 0; i < orders.size(); i++) {
            sql.append(i == 0 ? "(" : " or (");
            for (int j = 0; j < i; j++) {
                sql.append(columns.get(j)).append(" = ? and ");
                params.add(DtoParams.toParameter(after.get(orders.get(j).property())));
            }
            sql.append(columns.get(i)).append(orders.get(i).ascending() ? " > ?" : " < ?").append(")");
            params.add(DtoParams.toParameter(after.get(orders.get(i).property())));
        }
    }

    /**
     * Rows exist after a page that was read backwards from a key and before a page that was read forwards from a key. The
     * other direction is known from the extra row that was read.
     */
    private <S, R> Slice<R> slice(List<S> rows, Plan plan, Function<S, R> item, BiFunction<S, String, Object> valueOf) {
        var more = rows.size() > plan.size();
        var page = new ArrayList<>(more ? rows.subList(0, plan.size()) : rows);
        if (plan.backward()) {
            Collections.reverse(page);
        }
        var fromKey = plan.key() != null;
        var hasNext = plan.backward() ? fromKey : more;
        var hasPrevious = plan.backward() ? more : fromKey;
        hasNext &= !page.isEmpty();
        hasPrevious &= !page.isEmpty();
        var items = page.stream().map(item).toList();
        return new Slice<>(items, hasNext, hasNext ? keyOf(plan, page.get(page.size() - 1), valueOf) : null, hasPrevious,
                hasPrevious ? keyOf(plan, page.get(0), valueOf) : null);
    }

    private <S> Map<String, Object> keyOf(Plan plan, S row, BiFunction<S, String, Object> valueOf) {
        var key = new LinkedHashMap<String, Object>();
        for (var o : plan.order().orders()) {
            var value = DtoParams.toParameter(valueOf.apply(row, o.property()));
            if (value == null) {
                throw new IllegalStateException("keyset property %s has a null value".formatted(o.property()));
            }
            key.put(o.property(), value);
        }
        return key;
    }
}
