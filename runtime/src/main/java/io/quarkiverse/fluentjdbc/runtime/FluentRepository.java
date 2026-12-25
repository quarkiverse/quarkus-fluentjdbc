package io.quarkiverse.fluentjdbc.runtime;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import javax.sql.DataSource;

import org.codejargon.fluentjdbc.api.FluentJdbc;
import org.codejargon.fluentjdbc.api.mapper.ObjectMappers;
import org.codejargon.fluentjdbc.api.query.Mapper;
import org.codejargon.fluentjdbc.api.query.Query;
import org.codejargon.fluentjdbc.api.query.SelectQuery;
import org.codejargon.fluentjdbc.api.query.UpdateResult;
import org.codejargon.fluentjdbc.api.query.UpdateResultGenKeys;

import io.quarkus.arc.Arc;
import io.vertx.core.json.JsonObject;

/**
 * Base class for repositories with the common CRUD operations, using only standard SQL so that it works on every database.
 * Extend it with the entity and id types and give the table and the id column:
 *
 * <pre>
 * &#64;ApplicationScoped
 * public class FruitRepository extends FluentRepository&lt;Fruit, UUID&gt; {
 *     public FruitRepository() {
 *         super("fruit", "id");
 *     }
 * }
 * </pre>
 *
 * The entity is a record or a class with a default constructor. Its field names map to column names in snake case
 * ({@code createdAt} to {@code created_at}). Everything is generated at build time, so no reflection is used.
 * <p>
 * Property names in {@link Sort}, in keyset paging and in the id are always checked against the fields of the entity, so
 * they can safely come from a request.
 * <p>
 * Joins are not part of the generated queries. For a query with joins, {@link #query()} and {@link #mapper()} give the
 * building blocks, and {@link #distinct(List)} removes the duplicates that a join with a collection gives.
 */
public abstract class FluentRepository<T, ID> {

    private static final Pattern SQL_NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)*");

    private final String table;
    private final String idColumn;

    private volatile Metadata<T> metadata;
    private volatile FluentJdbc jdbc;
    private volatile ObjectMappers objectMappers;
    private volatile Mapper<T> mapper;
    private volatile PagingDialect pagingDialect;

    protected FluentRepository(String table, String idColumn) {
        this.table = requireSqlName(table);
        this.idColumn = requireSqlName(idColumn);
    }

    // ----- building blocks

    protected final String table() {
        return table;
    }

    protected final String idColumn() {
        return idColumn;
    }

    /**
     * @return the mapper of a row of the entity, for custom queries
     */
    protected final Mapper<T> mapper() {
        var local = mapper;
        if (local == null) {
            local = objectMappers().forClass(metadata().entity);
            mapper = local;
        }
        return local;
    }

    /**
     * @return the mapper of a row of another type, such as a projection, for custom queries. The type needs a generated
     *         object mapper, which is created when the type is a class literal in the call: {@code mapper(Summary.class)}.
     */
    protected final <R> Mapper<R> mapper(Class<R> type) {
        return objectMappers().forClass(type);
    }

    /**
     * @return the column of the property, for custom queries
     * @throws IllegalArgumentException when the entity has no such property
     */
    protected final String column(String property) {
        return metadata().column(property);
    }

    /**
     * @return the comma separated columns of all properties of the entity
     */
    protected final String columns() {
        return metadata().columnList;
    }

    public final Query query() {
        var local = jdbc;
        if (local == null) {
            local = Arc.container().instance(FluentJdbc.class).get();
            jdbc = local;
        }
        return local.query();
    }

    // ----- reading

    public Optional<T> findById(ID id) {
        return query().select("select %s from %s where %s = ?".formatted(columns(), table, idColumn))
                .params(id)
                .firstResult(mapper());
    }

    public <R> Optional<R> findById(ID id, Class<R> type) {
        var projection = projection(type);
        return query().select("select %s from %s where %s = ?".formatted(projection.columns(), table, idColumn))
                .params(id)
                .firstResult(projection.mapper());
    }

    public List<T> findAll() {
        return findAll(Sort.unsorted());
    }

    public List<T> findAll(Sort sort) {
        return select(sort).listResult(mapper());
    }

    public <R> List<R> findAll(Class<R> type) {
        return findAll(Sort.unsorted(), type);
    }

    public <R> List<R> findAll(Sort sort, Class<R> type) {
        var projection = projection(type);
        return select(projection.columns(), sort).listResult(projection.mapper());
    }

    /**
     * Reads the rows that match a condition, for example {@code findBy("amount > ? and group_name = ?", 10, "x")}.
     * The condition is application-authored SQL without {@code where}; pass values only as {@code ?} parameters, never
     * concatenated into the condition. Use {@link #findAll()} to read every row.
     *
     * @throws IllegalArgumentException when the condition is null or blank
     */
    public List<T> findBy(String where, Object... params) {
        return findBy(Sort.unsorted(), where, params);
    }

    /**
     * Like {@link #findBy(String, Object...)}, in the order of the sort.
     */
    public List<T> findBy(Sort sort, String where, Object... params) {
        return selectBy(columns(), where, sort, params).listResult(mapper());
    }

    /**
     * Like {@link #findBy(String, Object...)}, reading only the fields of the projection type.
     */
    public <R> List<R> findBy(Class<R> type, String where, Object... params) {
        return findBy(Sort.unsorted(), type, where, params);
    }

    public <R> List<R> findBy(Sort sort, Class<R> type, String where, Object... params) {
        var projection = projection(type);
        return selectBy(projection.columns(), where, sort, params).listResult(projection.mapper());
    }

    /**
     * Reads one page of rows ordered by the id.
     */
    public Slice<T> findAll(Page page) {
        return findAll(Sort.unsorted(), page);
    }

    /**
     * Reads one page by offset. Use {@link #findAllKeyset(Sort, Map, int)} for large offsets. Without an explicit order,
     * the rows are ordered by the id to get stable pages.
     */
    public Slice<T> findAll(Sort sort, Page page) {
        var ordered = sort.isSorted() ? sort : Sort.asc(metadata().idProperty);
        return readPage(select(columns(), ordered, page), mapper(), page);
    }

    public <R> Slice<R> findAll(Page page, Class<R> type) {
        return findAll(Sort.unsorted(), page, type);
    }

    public <R> Slice<R> findAll(Sort sort, Page page, Class<R> type) {
        var ordered = sort.isSorted() ? sort : Sort.asc(metadata().idProperty);
        var projection = projection(type);
        return readPage(select(projection.columns(), ordered, page), projection.mapper(), page);
    }

    // ----- searching

    /**
     * Reads the rows matching the non-null fields of the criteria. Clauses use SQL column names and named parameters matching
     * criteria fields, or a bare column name that also matches a criteria field (which means equality). Referenced criteria
     * fields are matched by name. Clauses are joined with {@link QueryOperator#AND}.
     *
     * @param clauses SQL conditions written in application code, not supplied by a request
     * @param criteria values for the named parameters
     */
    public List<T> search(List<String> clauses, @DtoParam Object criteria) {
        return search(clauses, criteria, QueryOperator.AND, Sort.unsorted());
    }

    /**
     * Reads the rows matching the non-null fields of the criteria, joining clauses with the given operator.
     */
    public List<T> search(List<String> clauses, @DtoParam Object criteria, QueryOperator operator) {
        return search(clauses, criteria, operator, Sort.unsorted());
    }

    /**
     * Reads the rows matching the non-null fields of the criteria in the given order.
     */
    public List<T> search(List<String> clauses, @DtoParam Object criteria, Sort sort) {
        return search(clauses, criteria, QueryOperator.AND, sort);
    }

    /**
     * Reads the rows matching the non-null fields of the criteria, joining clauses with the given operator and ordering the
     * results.
     */
    public List<T> search(List<String> clauses, @DtoParam Object criteria, QueryOperator operator, Sort sort) {
        return searchSelect(columns(), clauses, criteria, operator, sort).listResult(mapper());
    }

    /**
     * Reads one page of rows matching the non-null fields of the criteria.
     */
    public Slice<T> search(List<String> clauses, @DtoParam Object criteria, Sort sort, Page page) {
        return search(clauses, criteria, QueryOperator.AND, sort, page);
    }

    /**
     * Reads one page of rows matching the non-null fields of the criteria, joining clauses with the given operator.
     */
    public Slice<T> search(List<String> clauses, @DtoParam Object criteria, QueryOperator operator, Sort sort, Page page) {
        var ordered = sort.isSorted() ? sort : Sort.asc(metadata().idProperty);
        return readPage(searchSelect(columns(), clauses, criteria, operator, ordered, page), mapper(), page);
    }

    /**
     * Reads rows matching the criteria as another type, such as a projection of the table.
     */
    public <R> List<R> search(List<String> clauses, @DtoParam Object criteria, Class<R> type) {
        return search(clauses, criteria, Sort.unsorted(), type);
    }

    /**
     * Reads rows matching the criteria as another type, in the given order.
     */
    public <R> List<R> search(List<String> clauses, @DtoParam Object criteria, Sort sort, Class<R> type) {
        return search(clauses, criteria, QueryOperator.AND, sort, type);
    }

    /**
     * Reads rows matching the criteria as another type, joining clauses with the given operator and ordering the results.
     */
    @SuppressWarnings("unchecked")
    public <R> List<R> search(List<String> clauses, @DtoParam Object criteria, QueryOperator operator, Sort sort,
            Class<R> type) {
        if (type == metadata().entity) {
            return (List<R>) search(clauses, criteria, operator, sort);
        }
        var projection = projection(type);
        return searchSelect(projection.columns(), clauses, criteria, operator, sort).listResult(projection.mapper());
    }

    public <R> Slice<R> search(List<String> clauses, @DtoParam Object criteria, Sort sort, Page page, Class<R> type) {
        return search(clauses, criteria, QueryOperator.AND, sort, page, type);
    }

    public <R> Slice<R> search(List<String> clauses, @DtoParam Object criteria, QueryOperator operator, Sort sort,
            Page page, Class<R> type) {
        var ordered = sort.isSorted() ? sort : Sort.asc(metadata().idProperty);
        var projection = projection(type);
        return readPage(searchSelect(projection.columns(), clauses, criteria, operator, ordered, page), projection.mapper(),
                page);
    }

    /**
     * Reads rows matching the conditions in a dynamic query.
     */
    public List<T> search(DynamicQuery query) {
        return search(query, Sort.unsorted());
    }

    /**
     * Reads rows matching a dynamic query in the given order.
     */
    public List<T> search(DynamicQuery query, Sort sort) {
        return searchSelect(columns(), query, sort).listResult(mapper());
    }

    /**
     * Reads one page of the rows that match a dynamic query, by offset like {@link #findAll(Sort, Page)}.
     */
    public Slice<T> search(DynamicQuery query, Sort sort, Page page) {
        var ordered = sort.isSorted() ? sort : Sort.asc(metadata().idProperty);
        return readPage(searchSelect(columns(), query, ordered, page), mapper(), page);
    }

    /**
     * Reads the rows that match a dynamic query as another type, such as a projection of the table. The type needs a
     * generated object mapper, which is created when the type is a class literal in the call:
     * {@code repository.search(query, Summary.class)}.
     */
    public <R> List<R> search(DynamicQuery query, Class<R> type) {
        return search(query, Sort.unsorted(), type);
    }

    /**
     * Like {@link #search(DynamicQuery, Class)}, in the given order. The type must again be the last argument and a
     * class literal.
     */
    @SuppressWarnings("unchecked")
    public <R> List<R> search(DynamicQuery query, Sort sort, Class<R> type) {
        if (type == metadata().entity) {
            return (List<R>) search(query, sort);
        }
        var projection = projection(type);
        return searchSelect(projection.columns(), query, sort).listResult(projection.mapper());
    }

    public <R> Slice<R> search(DynamicQuery query, Sort sort, Page page, Class<R> type) {
        var ordered = sort.isSorted() ? sort : Sort.asc(metadata().idProperty);
        var projection = projection(type);
        return readPage(searchSelect(projection.columns(), query, ordered, page), projection.mapper(), page);
    }

    /**
     * Reads the first page of a keyset paged query. The key must identify a row uniquely, so end it with the id.
     *
     * @param order the key: properties and directions, which is also the order of the result
     * @param size the maximum number of rows
     */
    public Slice<T> findAllKeyset(Sort order, int size) {
        return findAllKeyset(order, null, size);
    }

    /**
     * Reads a page of rows after the given key, with an index lookup instead of reading and skipping all previous rows. The
     * next page is requested with {@link Slice#nextKey()}.
     *
     * @param order the key: properties and directions, which is also the order of the result. Must identify a row uniquely,
     *        so end it with the id. The values of the key must not be {@code null}.
     * @param after the values of the key of the last row of the previous page, or {@code null} for the first page
     * @param size the maximum number of rows
     */
    public Slice<T> findAllKeyset(Sort order, Map<String, Object> after, int size) {
        return readKeyset(order, after, false, size);
    }

    /**
     * Reads the page of rows before the given key, to go back one page. The rows keep the order of {@code order}. The page
     * before is requested with {@link Slice#previousKey()}, and the page that was left with {@link Slice#nextKey()}.
     *
     * @param order the key, as for {@link #findAllKeyset(Sort, Map, int)}
     * @param before the values of the key of the first row of the page that is left
     * @param size the maximum number of rows
     */
    public Slice<T> findAllKeysetBefore(Sort order, Map<String, Object> before, int size) {
        return readKeyset(order, requireKey(before), true, size);
    }

    public <R> Slice<R> findAllKeyset(Sort order, int size, Class<R> type) {
        return findAllKeyset(order, null, size, type);
    }

    public <R> Slice<R> findAllKeyset(Sort order, Map<String, Object> after, int size, Class<R> type) {
        return readKeyset(order, after, false, size, type);
    }

    public <R> Slice<R> findAllKeysetBefore(Sort order, Map<String, Object> before, int size, Class<R> type) {
        return readKeyset(order, requireKey(before), true, size, type);
    }

    private Map<String, Object> requireKey(Map<String, Object> key) {
        if (key == null) {
            throw new IllegalArgumentException("the key must not be null");
        }
        return key;
    }

    private Slice<T> readKeyset(Sort order, Map<String, Object> key, boolean backward, int size) {
        validateKeyset(order, size);
        var keyColumns = new ArrayList<String>();
        for (var o : order.orders()) {
            keyColumns.add(metadata().column(o.property()));
        }
        var queryOrder = backward ? reversed(order) : order;
        var sql = new StringBuilder("select ").append(columns()).append(" from ").append(table);
        var params = new ArrayList<Object>();
        if (key != null) {
            sql.append(" where ");
            appendAfter(sql, params, queryOrder, keyColumns, key);
        }
        sql.append(orderBy(queryOrder));
        var items = query().select(sql.toString())
                .params(params)
                .maxRows((long) size + 1)
                .listResult(mapper());
        var more = items.size() > size;
        var page = new ArrayList<>(more ? items.subList(0, size) : items);
        if (backward) {
            Collections.reverse(page);
        }
        return keysetSlice(page, more, backward, key != null,
                row -> keyOf(order, property -> metadata().values(page.get(row)).get(property)));
    }

    private void validateKeyset(Sort order, int size) {
        if (size < 1) {
            throw new IllegalArgumentException("size must be at least 1");
        }
        if (!order.isSorted()) {
            throw new IllegalArgumentException("keyset paging needs at least one key property");
        }
    }

    private Sort reversed(Sort order) {
        return new Sort(order.orders().stream().map(o -> new Sort.Order(o.property(), !o.ascending())).toList());
    }

    private Map<String, Object> keyOf(Sort order, Function<String, Object> valueOf) {
        var key = new LinkedHashMap<String, Object>();
        for (var o : order.orders()) {
            var value = DtoParams.toParameter(valueOf.apply(o.property()));
            if (value == null) {
                throw new IllegalStateException("keyset property %s has a null value".formatted(o.property()));
            }
            key.put(o.property(), value);
        }
        return key;
    }

    /**
     * Rows exist after a page that was read backwards from a key and before a page that was read forwards from a key. The
     * other direction is known from the extra row that was read.
     */
    private <R> Slice<R> keysetSlice(List<R> items, boolean more, boolean backward, boolean fromKey,
            Function<Integer, Map<String, Object>> keyAt) {
        var hasNext = backward ? fromKey : more;
        var hasPrevious = backward ? more : fromKey;
        hasNext &= !items.isEmpty();
        hasPrevious &= !items.isEmpty();
        return new Slice<>(items, hasNext, hasNext ? keyAt.apply(items.size() - 1) : null, hasPrevious,
                hasPrevious ? keyAt.apply(0) : null);
    }

    private <R> Slice<R> readKeyset(Sort order, Map<String, Object> key, boolean backward, int size, Class<R> type) {
        validateKeyset(order, size);
        var projection = projection(type);
        var selected = new LinkedHashSet<>(projection.columnNames());
        var keyColumns = new ArrayList<String>();
        for (var o : order.orders()) {
            var column = metadata().column(o.property());
            keyColumns.add(column);
            selected.add(column);
        }
        var selectedColumns = List.copyOf(selected);
        var entityMapper = generatedMapper(metadata().entity);
        var entityNames = List.of(entityMapper.fieldNames());
        var indexes = new int[entityNames.size()];
        for (int i = 0; i < order.orders().size(); i++) {
            var index = entityNames.indexOf(order.orders().get(i).property());
            if (index < 0) {
                throw new IllegalStateException("No mapper field for keyset property " + order.orders().get(i).property());
            }
            indexes[index] = selectedColumns.indexOf(keyColumns.get(i)) + 1;
        }
        var sql = new StringBuilder("select ").append(String.join(", ", selectedColumns)).append(" from ").append(table);
        var params = new ArrayList<Object>();
        var queryOrder = backward ? reversed(order) : order;
        if (key != null) {
            sql.append(" where ");
            appendAfter(sql, params, queryOrder, keyColumns, key);
        }
        sql.append(orderBy(queryOrder));
        var rows = query().select(sql.toString()).params(params).maxRows((long) size + 1)
                .listResult(rs -> new KeysetRow<>(projection.mapper().map(rs), entityMapper.readFields(rs, indexes)));
        var more = rows.size() > size;
        var page = new ArrayList<>(more ? rows.subList(0, size) : rows);
        if (backward) {
            Collections.reverse(page);
        }
        var items = page.stream().map(KeysetRow::value).toList();
        return keysetSlice(items, more, backward, key != null,
                row -> keyOf(order, property -> page.get(row).keys()[entityNames.indexOf(property)]));
    }

    public long count() {
        return query().select("select count(*) from %s".formatted(table)).singleResult(rs -> rs.getLong(1));
    }

    public long countBy(List<String> clauses, @DtoParam Object params) {
        return countByDynamic(new DynamicQuery()
                .selectClauses(clauses.toArray(String[]::new))
                .paramsFromDto(params));
    }

    /**
     * Counts rows matching the conditions in a dynamic query. Clauses whose parameters are null are skipped,
     * and a query without clauses counts all rows.
     */
    public long countBy(DynamicQuery query) {
        return countByDynamic(query);
    }

    private long countByDynamic(DynamicQuery query) {
        var where = "";
        var params = new ArrayList<>();

        if (query.clauses != null && query.clauses.length > 0) {
            var built = query.build();
            where = built.query();
            if (!query.includeWhereKeyword && !where.isBlank()) {
                where = " where " + where;
            }
            params.addAll(built.parameters());
        }

        var sql = "select count(*) from %s%s".formatted(table, where);
        return this.query().select(sql).params(params).singleResult(rs -> rs.getLong(1));
    }

    public boolean existsById(ID id) {
        return query().select("select count(*) from %s where %s = ?".formatted(table, idColumn))
                .params(id)
                .singleResult(rs -> rs.getLong(1)) > 0;
    }

    // ----- writing

    /**
     * Inserts the non-null fields of the DTO as a row. A field that is {@code null} gets the default of the column.
     *
     * @param dto an entity or another DTO, with field names that match the columns
     */
    public UpdateResult insert(@DtoParam Object dto) {
        var values = writableValues(dto, false);
        return query().update(insertSql(values)).params(new ArrayList<>(values.values())).run();
    }

    /**
     * Inserts the DTO with the given id, which replaces an id that the DTO has itself.
     */
    public UpdateResult insert(ID id, @DtoParam Object dto) {
        var values = withId(id, dto);
        return query().update(insertSql(values)).params(new ArrayList<>(values.values())).run();
    }

    /**
     * Inserts like {@link #insert(Object)} and reads the keys that the database generated.
     */
    public <K> UpdateResultGenKeys<K> insert(@DtoParam Object dto, Mapper<K> keyMapper) {
        var values = writableValues(dto, false);
        return query().update(insertSql(values)).params(new ArrayList<>(values.values())).runFetchGenKeys(keyMapper);
    }

    /**
     * Runs an update. The statement is either complete, for any table, or the part after the table name:
     * <ul>
     * <li>{@code update("set a = ?, b = ? where name in (:names)", ...)} runs {@code update
     *
    <table>
     *  set a = ?, ...}; the
     * keyword {@code set} is optional</li>
     * <li>{@code update("update other_table set a = ? where xyz = ?", ...)} runs as it is</li>
     * </ul>
     * The statement is application-authored SQL; pass values only as parameters, never concatenated into it.
     *
     * @throws IllegalArgumentException when the statement is null or blank
     */
    public UpdateResult update(String statement, Object... params) {
        return query().update(updateSql(statement)).params(params).run();
    }

    /**
     * Runs an update like {@link #update(String, Object...)} with named parameters, where a collection expands to a list
     * of values: {@code update("set a = :a where name in (:names)", Map.of("a", 1, "names", List.of("x", "y")))}.
     */
    public UpdateResult update(String statement, Map<String, ?> namedParams) {
        return query().update(updateSql(statement)).namedParams(namedParams).run();
    }

    /**
     * Updates the non-null fields of the DTO of the row with the id. The id itself is never updated.
     *
     * @throws IllegalArgumentException when the DTO has no field with a value
     */
    public UpdateResult updateDynamic(ID id, @DtoParam Object dto) {
        var values = writableValues(dto, true);
        if (values.isEmpty()) {
            throw new IllegalArgumentException("nothing to update: all fields of the DTO are null");
        }
        var set = new StringBuilder();
        for (var column : values.keySet()) {
            set.append(set.isEmpty() ? "" : ", ").append(column).append(" = ?");
        }
        var params = new ArrayList<Object>(values.values());
        params.add(id);
        return query().update("update %s set %s where %s = ?".formatted(table, set, idColumn)).params(params).run();
    }

    /**
     * Updates the rows that match the condition, with the set clauses of which the DTO has a value, like
     * {@link #search(List, Object)} does for reading: {@code updateDynamic(List.of("name = :name", "price = :price"),
     * "id = :id", dto)}. A clause is left out when the DTO has no value for its parameter. Without a condition
     * ({@code where} is {@code null}) every row is updated.
     *
     * @throws IllegalStateException when no clause has a value
     */
    public UpdateResult updateDynamic(List<String> setClauses, String where, @DtoParam Object dto) {
        if (setClauses == null || setClauses.stream().anyMatch(clause -> clause == null)) {
            throw new IllegalArgumentException("Set clauses must not be null");
        }
        if (dto == null) {
            throw new IllegalArgumentException("Update DTO must not be null");
        }
        return updateDynamic(new DynamicQuery.UpdateQuery(setClauses.toArray(String[]::new)).where(where).paramsFromDto(dto));
    }

    /**
     * Updates the rows of a dynamic update query, for full control of the clauses and the parameters. The query has no
     * condition unless it sets one, so it then updates every row.
     */
    public UpdateResult updateDynamic(DynamicQuery.UpdateQuery query) {
        var built = query.paramNamer(QueryParamNamer.UNNUMBERED).build();
        return query().update("update %s %s".formatted(table, built.query())).params(built.parameters()).run();
    }

    public UpdateResult deleteById(ID id) {
        return query().update("delete from %s where %s = ?".formatted(table, idColumn)).params(id).run();
    }

    /**
     * Deletes the rows that match a condition, for example {@code deleteBy("amount > ? and group_name = ?", 10, "x")}.
     * The condition is application-authored SQL without {@code where}; pass values only as {@code ?} parameters, never
     * concatenated into the condition. Use {@link #deleteAll()} to delete every row.
     *
     * @throws IllegalArgumentException when the condition is null or blank
     */
    public UpdateResult deleteBy(String where, Object... params) {
        if (where == null || where.isBlank()) {
            throw new IllegalArgumentException("where condition is required, use deleteAll() to delete all rows");
        }
        return query().update("delete from %s where %s".formatted(table, where)).params(params).run();
    }

    public UpdateResult deleteAll() {
        return query().update("delete from %s".formatted(table)).run();
    }

    // ----- results of joins

    /**
     * Removes the duplicate entities that a join with a collection gives, keeping the first row of each id and the order of
     * the rows.
     */
    public List<T> distinct(List<T> rows) {
        var entityMetadata = metadata();
        return distinct(rows, row -> entityMetadata.reader.values(row)[entityMetadata.idIndex]);
    }

    /**
     * Removes the duplicate rows of a join, keeping the first row of each key and the order of the rows.
     */
    public <R, K> List<R> distinct(List<R> rows, Function<? super R, K> key) {
        var unique = new LinkedHashMap<K, R>();
        for (var row : rows) {
            unique.putIfAbsent(key.apply(row), row);
        }
        return new ArrayList<>(unique.values());
    }

    // ----- internals

    private record Projection<R>(List<String> columnNames, Mapper<R> mapper) {
        String columns() {
            return String.join(", ", this.columnNames);
        }
    }

    private record KeysetRow<R>(R value, Object[] keys) {
    }

    @SuppressWarnings("unchecked")
    private <R> Projection<R> projection(Class<R> type) {
        if (type == Map.class) {
            return new Projection<>(List.copyOf(metadata().columns.values()),
                    (Mapper<R>) propertyMapper(LinkedHashMap<String, Object>::new, (row, key, value) -> row.put(key, value)));
        }
        if (type == JsonObject.class) {
            return new Projection<>(List.copyOf(metadata().columns.values()),
                    (Mapper<R>) propertyMapper(JsonObject::new, (json, key, value) -> json.put(key, value)));
        }
        var rowMapper = generatedMapper(type);
        var selected = new LinkedHashSet<String>();
        for (var field : rowMapper.fieldNames()) {
            var matches = metadata().columns.values().stream().filter(column -> rowMapper.matches(field, column)).toList();
            if (matches.isEmpty()) {
                selected.add(requireSqlName(toColumn(field)));
            } else {
                selected.addAll(matches);
            }
        }
        if (selected.isEmpty()) {
            throw new IllegalArgumentException("Projection %s has no fields".formatted(type.getName()));
        }
        return new Projection<>(List.copyOf(selected), rowMapper);
    }

    /**
     * Maps a row to the properties of the entity, so the keys are camel case like the fields of a record.
     */
    private <R> Mapper<R> propertyMapper(Supplier<R> factory, PropertySetter<R> setter) {
        var properties = properties();
        return rs -> {
            var row = factory.get();
            var resultMetadata = rs.getMetaData();
            for (int i = 1; i <= resultMetadata.getColumnCount(); i++) {
                var label = resultMetadata.getColumnLabel(i).toLowerCase(Locale.ROOT);
                setter.set(row, properties.getOrDefault(label, toProperty(label)), rs.getObject(i));
            }
            return row;
        };
    }

    private Map<String, String> properties() {
        var result = new HashMap<String, String>();
        metadata().columns.forEach((property, column) -> result.put(column.toLowerCase(Locale.ROOT), property));
        return result;
    }

    @FunctionalInterface
    private interface PropertySetter<R> {
        void set(R row, String key, Object value);
    }

    private <R> GeneratedObjectMapper<R> generatedMapper(Class<R> type) {
        var result = objectMappers().forClass(type);
        if (result instanceof GeneratedObjectMapper<R> generated) {
            return generated;
        }
        throw new IllegalStateException("No generated mapper for projection " + type.getName());
    }

    private SelectQuery select(Sort sort) {
        return select(columns(), sort);
    }

    private SelectQuery select(String selectedColumns, Sort sort) {
        return query().select("select %s from %s%s".formatted(selectedColumns, table, orderBy(sort)));
    }

    private SelectQuery selectBy(String selectedColumns, String where, Sort sort, Object[] params) {
        if (where == null || where.isBlank()) {
            throw new IllegalArgumentException("where condition is required, use findAll() to read all rows");
        }
        return query().select("select %s from %s where %s%s".formatted(selectedColumns, table, where, orderBy(sort)))
                .params(params);
    }

    private SelectQuery select(String selectedColumns, Sort sort, Page page) {
        return pagedSelect("select %s from %s%s".formatted(selectedColumns, table, orderBy(sort)), List.of(), page);
    }

    private SelectQuery searchSelect(String columns, DynamicQuery query, Sort sort) {
        return searchSelect(columns, query, sort, null);
    }

    private SelectQuery searchSelect(String columns, DynamicQuery query, Sort sort, Page page) {
        var built = query.build();
        var where = built.query();
        if (!query.includeWhereKeyword && !where.isBlank()) {
            where = " where " + where;
        }
        var sql = "select %s from %s%s%s".formatted(columns, table, where, orderBy(sort));
        return page == null ? query().select(sql).params(built.parameters()) : pagedSelect(sql, built.parameters(), page);
    }

    private SelectQuery searchSelect(String columns, List<String> clauses, Object criteria,
            QueryOperator operator, Sort sort) {
        return searchSelect(columns, clauses, criteria, operator, sort, null);
    }

    private SelectQuery searchSelect(String columns, List<String> clauses, Object criteria,
            QueryOperator operator, Sort sort, Page page) {
        if (clauses == null || clauses.stream().anyMatch(clause -> clause == null)) {
            throw new IllegalArgumentException("Search clauses must not be null");
        }
        if (criteria == null) {
            throw new IllegalArgumentException("Search criteria must not be null");
        }
        if (operator != QueryOperator.AND && operator != QueryOperator.OR) {
            throw new IllegalArgumentException("Search clauses can only be joined with AND or OR");
        }
        var dynamicQuery = new DynamicQuery()
                .selectClauses(clauses.toArray(String[]::new))
                .operator(operator);
        if (!clauses.isEmpty()) {
            dynamicQuery.paramsFromDto(criteria);
        }
        return searchSelect(columns, dynamicQuery, sort, page);
    }

    private SelectQuery pagedSelect(String sql, List<?> params, Page page) {
        var dialect = pagingDialect();
        return dialect.parameters(query().select(dialect.sql(sql)).params(params), page);
    }

    private PagingDialect pagingDialect() {
        var dialect = this.pagingDialect;
        if (dialect == null) {
            synchronized (this) {
                dialect = this.pagingDialect;
                if (dialect == null) {
                    dialect = PagingDialect.detect(Arc.container().instance(DataSource.class).get());
                    this.pagingDialect = dialect;
                }
            }
        }
        return dialect;
    }

    private <R> Slice<R> readPage(SelectQuery select, Mapper<R> rowMapper, Page page) {
        if (pagingDialect() != PagingDialect.FALLBACK) {
            var items = select.listResult(rowMapper);
            var hasNext = items.size() > page.size();
            return new Slice<>(hasNext ? items.subList(0, page.size()) : items, hasNext, null);
        }
        var items = new ArrayList<R>();
        var skipped = new long[] { 0 };
        select.maxRows(page.offset() + page.size() + 1L).iterateResult(rs -> {
            if (skipped[0]++ >= page.offset()) {
                items.add(rowMapper.map(rs));
            }
        });
        var hasNext = items.size() > page.size();
        return new Slice<>(hasNext ? items.subList(0, page.size()) : items, hasNext, null);
    }

    private String orderBy(Sort sort) {
        if (!sort.isSorted()) {
            return "";
        }
        var parts = new ArrayList<String>();
        for (var o : sort.orders()) {
            parts.add("%s %s".formatted(metadata().column(o.property()), o.ascending() ? "asc" : "desc"));
        }
        return " order by %s".formatted(String.join(", ", parts));
    }

    /**
     * Builds {@code (a > ?) or (a = ? and b > ?) ...}, which every database understands, unlike a row value comparison.
     */
    private void appendAfter(StringBuilder sql, List<Object> params, Sort order, List<String> columns,
            Map<String, Object> after) {
        var orders = order.orders();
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

    private String updateSql(String statement) {
        if (statement == null || statement.isBlank()) {
            throw new IllegalArgumentException("update statement is required");
        }
        var trimmed = statement.strip();
        if (startsWithKeyword(trimmed, "update")) {
            return trimmed;
        }
        var assignments = startsWithKeyword(trimmed, "set") ? trimmed.substring(3).stripLeading() : trimmed;
        return "update %s set %s".formatted(table, assignments);
    }

    private static boolean startsWithKeyword(String statement, String keyword) {
        return statement.regionMatches(true, 0, keyword, 0, keyword.length())
                && (statement.length() == keyword.length() || Character.isWhitespace(statement.charAt(keyword.length())));
    }

    private LinkedHashMap<String, Object> writableValues(Object dto, boolean withoutId) {
        var values = new LinkedHashMap<String, Object>();
        for (var entry : DtoParams.toMap(dto).entrySet()) {
            var column = toColumn(entry.getKey());
            if (entry.getValue() != null && !(withoutId && column.equalsIgnoreCase(idColumn))) {
                values.put(requireSqlName(column), entry.getValue());
            }
        }
        return values;
    }

    private LinkedHashMap<String, Object> withId(ID id, Object dto) {
        var values = new LinkedHashMap<String, Object>();
        values.put(idColumn, DtoParams.toParameter(id));
        writableValues(dto, true).forEach(values::putIfAbsent);
        return values;
    }

    private String insertSql(Map<String, Object> values) {
        if (values.isEmpty()) {
            throw new IllegalArgumentException("nothing to insert: all fields of the DTO are null");
        }
        return "insert into %s (%s) values (%s)".formatted(table, String.join(", ", values.keySet()),
                "?, ".repeat(values.size() - 1) + "?");
    }

    private ObjectMappers objectMappers() {
        var local = objectMappers;
        if (local == null) {
            local = Arc.container().instance(ObjectMappers.class).get();
            objectMappers = local;
        }
        return local;
    }

    private Metadata<T> metadata() {
        var local = metadata;
        if (local == null) {
            local = new Metadata<>(entityType(), idColumn);
            metadata = local;
        }
        return local;
    }

    @SuppressWarnings("unchecked")
    private Class<T> entityType() {
        return (Class<T>) RepositoryRegistry.entityOf(getClass());
    }

    static String toColumn(String property) {
        var result = new StringBuilder(property.length() + 4);
        for (int i = 0; i < property.length(); i++) {
            char c = property.charAt(i);
            if (Character.isUpperCase(c) && i > 0 && property.charAt(i - 1) != '_') {
                result.append('_');
            }
            result.append(Character.toLowerCase(c));
        }
        return result.toString();
    }

    /**
     * The inverse of {@link #toColumn(String)}, for a column that is not a property of the entity.
     */
    static String toProperty(String column) {
        var result = new StringBuilder(column.length());
        var upper = false;
        for (int i = 0; i < column.length(); i++) {
            char c = column.charAt(i);
            if (c == '_' && i > 0) {
                upper = true;
            } else {
                result.append(upper ? Character.toUpperCase(c) : c);
                upper = false;
            }
        }
        return result.toString();
    }

    private static String requireSqlName(String name) {
        if (name == null || !SQL_NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("not a valid table or column name: %s".formatted(name));
        }
        return name;
    }

    /**
     * What the repository knows of its entity, read through the generated reader.
     */
    private static final class Metadata<T> {

        final Class<T> entity;
        final GeneratedDtoReader<T> reader;
        final Map<String, String> columns = new LinkedHashMap<>();
        final String idProperty;
        final int idIndex;
        final String columnList;

        Metadata(Class<T> entity, String idColumn) {
            this.entity = entity;
            this.reader = DtoReaderRegistry.find(entity);
            if (reader == null) {
                throw new IllegalStateException(
                        "No reader was generated for %s, is it a record or a class with a default constructor?"
                                .formatted(entity.getName()));
            }
            String found = null;
            int foundIndex = -1;
            var names = reader.fieldNames();
            for (int i = 0; i < names.length; i++) {
                var name = names[i];
                var column = toColumn(name);
                columns.put(name, column);
                if (column.toLowerCase(Locale.ROOT).equals(idColumn.toLowerCase(Locale.ROOT))) {
                    found = name;
                    foundIndex = i;
                }
            }
            if (found == null) {
                throw new IllegalStateException("%s has no field for the id column %s".formatted(entity.getName(), idColumn));
            }
            this.idProperty = found;
            this.idIndex = foundIndex;
            this.columnList = String.join(", ", columns.values());
        }

        String column(String property) {
            var column = columns.get(property);
            if (column == null) {
                throw new IllegalArgumentException("unknown property %s of %s".formatted(property, entity.getSimpleName()));
            }
            return column;
        }

        Map<String, Object> values(T row) {
            var names = reader.fieldNames();
            var values = reader.values(row);
            var result = new LinkedHashMap<String, Object>();
            for (int i = 0; i < names.length; i++) {
                result.put(names[i], values[i]);
            }
            return result;
        }
    }
}
