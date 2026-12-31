package io.quarkiverse.fluentjdbc.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.codejargon.fluentjdbc.api.FluentJdbc;
import org.codejargon.fluentjdbc.api.mapper.ObjectMappers;
import org.codejargon.fluentjdbc.api.query.listen.AfterQueryListener;
import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.fluentjdbc.runtime.repository.DynamicQuery;
import io.quarkiverse.fluentjdbc.runtime.repository.FluentRepository;
import io.quarkiverse.fluentjdbc.runtime.repository.Page;
import io.quarkiverse.fluentjdbc.runtime.repository.QueryOperator;
import io.quarkiverse.fluentjdbc.runtime.repository.Sort;
import io.quarkus.arc.Unremovable;
import io.quarkus.test.QuarkusExtensionTest;
import io.vertx.core.json.JsonObject;

class FluentRepositoryTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(Item.class, NewItem.class, ItemPatch.class, ItemCriteria.class, RangeCriteria.class,
                            ItemSummary.class, NameSummary.class, GroupSummary.class, ExtraSummary.class, JoinedSummary.class,
                            DynamicQueryId.class,
                            ItemRepository.class, StrictItem.class, StrictRepository.class, QueryCapture.class,
                            Thing.class, NewThing.class, ThingRepository.class)
                    .addAsResource("application.properties"));

    @Inject
    FluentJdbc jdbc;

    @Inject
    ThingRepository things;

    @Inject
    ItemRepository repository;

    @Inject
    StrictRepository strictRepository;

    @Inject
    ObjectMappers objectMappers;

    @BeforeEach
    void createTable() {
        jdbc.query().update("drop table if exists repo_item").run();
        jdbc.query().update(
                "create table repo_item (id bigint primary key, name varchar(50), amount int, group_name varchar(50), extra varchar(50))")
                .run();
    }

    private void insertItems() {
        // names are not sorted by id, and amount has duplicates
        repository.insert(new NewItem(1L, "d", 10, "x"));
        repository.insert(new NewItem(2L, "a", 20, "x"));
        repository.insert(new NewItem(3L, "c", 20, "y"));
        repository.insert(new NewItem(4L, "b", 30, "y"));
        repository.insert(new NewItem(5L, "e", 30, null));
    }

    @Test
    void crud() {
        assertEquals(1, repository.insert(new NewItem(1L, "apple", 3, "fruit")).affectedRows());

        assertEquals(new Item(1L, "apple", 3, "fruit"), repository.findById(1L).orElseThrow());
        assertTrue(repository.existsById(1L));
        assertEquals(1, repository.count());

        repository.updateDynamic(1L, new ItemPatch("pear", null));
        assertEquals(new Item(1L, "pear", 3, "fruit"), repository.findById(1L).orElseThrow());

        assertThrows(IllegalArgumentException.class, () -> repository.updateDynamic(1L, new ItemPatch(null, null)));

        assertEquals(1, repository.deleteById(1L).affectedRows());
        assertTrue(repository.findById(1L).isEmpty());
        assertFalse(repository.existsById(1L));
    }

    @Test
    void updatesWithStatement() {
        insertItems();

        assertEquals(2, repository.update("set amount = ? where group_name = ?", 99, "x").affectedRows());
        assertEquals(1, repository.update("amount = ?, name = ? where id = ?", 5, "z", 3L).affectedRows());
        assertEquals(new Item(3L, "z", 5, "y"), repository.findById(3L).orElseThrow());
        assertEquals(99, repository.findById(1L).orElseThrow().amount());
        assertEquals(5, repository.update("extra = ?", "all").affectedRows());
    }

    @Test
    void updatesWithCompleteStatement() {
        insertItems();

        assertEquals(1, repository.update("UPDATE repo_item SET amount = ? WHERE id = ?", 7, 4L).affectedRows());
        assertEquals(7, repository.findById(4L).orElseThrow().amount());
        assertThrows(IllegalArgumentException.class, () -> repository.update(" "));
    }

    @Test
    void updatesWithListParameter() {
        insertItems();

        assertEquals(2, repository.update("amount = :amount where name in (:names)",
                Map.of("amount", 0, "names", List.of("a", "b"))).affectedRows());
        assertEquals(0, repository.findById(2L).orElseThrow().amount());
        assertEquals(0, repository.findById(4L).orElseThrow().amount());
        assertEquals(10, repository.findById(1L).orElseThrow().amount());
    }

    @Test
    void updatesDynamicWithClauses() {
        insertItems();

        assertEquals(1, repository.updateDynamic(List.of("name = :name", "amount = :amount"), "id = :id",
                new ItemChange(2L, "pear", null)).affectedRows());
        assertEquals(new Item(2L, "pear", 20, "x"), repository.findById(2L).orElseThrow());
        assertThrows(IllegalStateException.class, () -> repository.updateDynamic(List.of("name = :name"), "id = :id",
                new ItemChange(2L, null, null)));
    }

    @Test
    void updatesDynamicWithoutCondition() {
        insertItems();

        assertEquals(5,
                repository.updateDynamic(List.of("amount = :amount"), null, new ItemChange(null, null, 1)).affectedRows());
        assertEquals(1, repository.findById(5L).orElseThrow().amount());
    }

    @Test
    void updatesDynamicWithQuery() {
        insertItems();

        var query = new DynamicQuery.UpdateQuery(new String[] { "amount = :amount" }).where("group_name = :groupName")
                .paramsFromDto(new ItemCriteria(3, "y"));
        assertEquals(2, repository.updateDynamic(query).affectedRows());
        assertEquals(3, repository.findById(4L).orElseThrow().amount());
    }

    @Test
    void insertsWithGivenId() {
        repository.insert(9L, new ItemPatch("plum", 2));
        assertEquals(new Item(9L, "plum", 2, null), repository.findById(9L).orElseThrow());
    }

    @Test
    void insertsWithUuidId() {
        jdbc.query().update("drop table if exists repo_thing").run();
        jdbc.query().update("create table repo_thing (id uuid primary key, name varchar(50))").run();

        var id = UUID.randomUUID();
        things.insert(id, new NewThing("a"));
        assertEquals(new Thing(id, "a"), things.findById(id).orElseThrow());
    }

    @Test
    void generatesReadersForDtosOfInsertUpdateAndSearch() throws ClassNotFoundException {
        for (var dto : List.of(NewThing.class, ItemPatch.class, ItemCriteria.class)) {
            Class.forName(dto.getName() + "$$FluentJdbcDtoReader", false, dto.getClassLoader());
        }
    }

    @Test
    void insertsEntity() {
        repository.insert(new Item(7L, "kiwi", 1, null));
        assertEquals(new Item(7L, "kiwi", 1, null), repository.findById(7L).orElseThrow());
    }

    @Test
    void findAllWithAndWithoutSort() {
        insertItems();

        assertEquals(List.of(1L, 2L, 3L, 4L, 5L), ids(repository.findAll()));
        assertEquals(List.of("a", "b", "c", "d", "e"), names(repository.findAll(Sort.by("name"))));
        assertEquals(List.of("e", "d", "c", "b", "a"), names(repository.findAll(Sort.desc("name"))));
        assertEquals(List.of(4L, 5L, 2L, 3L, 1L), ids(repository.findAll(Sort.desc("amount").thenAsc("id"))));
    }

    @Test
    void findAllWithPage() {
        insertItems();

        var first = repository.findAll(Page.of(0, 2));
        assertEquals(List.of(1L, 2L), ids(first.items()));
        assertTrue(first.hasNext());
        assertTrue(QueryCapture.sql.endsWith(" order by id asc limit ? offset ?"));

        var second = repository.findAll(Sort.by("name"), Page.of(1, 2));
        assertEquals(List.of("c", "d"), names(second.items()));
        assertTrue(second.hasNext());

        var last = repository.findAll(Sort.by("name"), Page.of(2, 2));
        assertEquals(List.of("e"), names(last.items()));
        assertFalse(last.hasNext());

        assertTrue(repository.findAll(Page.of(5, 2)).items().isEmpty());
        var exact = repository.findAll(Page.of(0, 5));
        assertEquals(5, exact.items().size());
        assertFalse(exact.hasNext());
        assertNull(exact.nextKey());
    }

    @Test
    void offsetFetchSyntaxBindsOffsetBeforeLimit() {
        insertItems();

        var ids = jdbc.query().select("select id from repo_item order by id offset ? rows fetch next ? rows only")
                .params(2L, 2L)
                .listResult(row -> row.getLong(1));
        assertEquals(List.of(3L, 4L), ids);
    }

    @Test
    void keysetPagingWithMultipleColumnsAndChaining() {
        insertItems();
        var order = Sort.desc("amount").thenAsc("id");

        var slice = repository.findAllKeyset(order, 2);
        assertEquals(List.of(4L, 5L), ids(slice.items()));
        assertTrue(slice.hasNext());
        assertEquals(Map.of("amount", 30, "id", 5L), slice.nextKey());

        slice = repository.findAllKeyset(order, slice.nextKey(), 2);
        assertEquals(List.of(2L, 3L), ids(slice.items()));
        assertTrue(slice.hasNext());

        slice = repository.findAllKeyset(order, slice.nextKey(), 2);
        assertEquals(List.of(1L), ids(slice.items()));
        assertFalse(slice.hasNext());
        assertNull(slice.nextKey());
    }

    @Test
    void keysetPagingAscending() {
        insertItems();
        var slice = repository.findAllKeyset(Sort.by("name"), Map.of("name", "b"), 10);
        assertEquals(List.of("c", "d", "e"), names(slice.items()));
        assertFalse(slice.hasNext());
    }

    @Test
    void keysetPagingBackwardsReturnsThePagesInReverse() {
        insertItems();
        var order = Sort.desc("amount").thenAsc("id");

        var first = repository.findAllKeyset(order, 2);
        assertFalse(first.hasPrevious());
        assertNull(first.previousKey());

        var second = repository.findAllKeyset(order, first.nextKey(), 2);
        assertEquals(List.of(2L, 3L), ids(second.items()));
        assertTrue(second.hasPrevious());
        assertEquals(Map.of("amount", 20, "id", 2L), second.previousKey());

        var third = repository.findAllKeyset(order, second.nextKey(), 2);
        assertEquals(List.of(1L), ids(third.items()));
        assertTrue(third.hasPrevious());

        var back = repository.findAllKeysetBefore(order, third.previousKey(), 2);
        assertEquals(List.of(2L, 3L), ids(back.items()));
        assertTrue(back.hasNext());
        assertEquals(second.nextKey(), back.nextKey());
        assertTrue(back.hasPrevious());

        back = repository.findAllKeysetBefore(order, back.previousKey(), 2);
        assertEquals(List.of(4L, 5L), ids(back.items()));
        assertTrue(back.hasNext());
        assertFalse(back.hasPrevious());
        assertNull(back.previousKey());
    }

    @Test
    void keysetPagingBackwardsAscendingWithPartialPage() {
        insertItems();
        var slice = repository.findAllKeysetBefore(Sort.by("name"), Map.of("name", "c"), 10);
        assertEquals(List.of("a", "b"), names(slice.items()));
        assertFalse(slice.hasPrevious());
        assertTrue(slice.hasNext());

        slice = repository.findAllKeysetBefore(Sort.by("name"), Map.of("name", "a"), 10);
        assertTrue(slice.items().isEmpty());
        assertFalse(slice.hasNext());
        assertFalse(slice.hasPrevious());
    }

    @Test
    void projectedKeysetPagingBackwards() {
        insertItems();
        var order = Sort.by("id");

        var second = repository.findAllKeyset(order, Map.of("id", 2L), 2, ItemSummary.class);
        assertEquals(List.of(3L, 4L), second.items().stream().map(ItemSummary::id).toList());
        assertTrue(second.hasPrevious());
        assertEquals(Map.of("id", 3L), second.previousKey());

        var back = repository.findAllKeysetBefore(order, second.previousKey(), 2, ItemSummary.class);
        assertEquals(List.of(1L, 2L), back.items().stream().map(ItemSummary::id).toList());
        assertFalse(back.hasPrevious());
        assertEquals(Map.of("id", 2L), back.nextKey());
    }

    @Test
    void keysetBeforeRejectsInvalidInput() {
        assertThrows(IllegalArgumentException.class, () -> repository.findAllKeysetBefore(Sort.by("id"), null, 2));
        assertThrows(IllegalArgumentException.class, () -> repository.findAllKeysetBefore(Sort.by("id"), Map.of(), 2));
        assertThrows(IllegalArgumentException.class, () -> repository.findAllKeysetBefore(Sort.by("id"), Map.of("id", 1L), 0));
    }

    @Test
    void keysetRejectsInvalidInput() {
        assertThrows(IllegalArgumentException.class, () -> repository.findAllKeyset(Sort.unsorted(), 2));
        assertThrows(IllegalArgumentException.class, () -> repository.findAllKeyset(Sort.by("id"), Map.of(), 2));
        assertThrows(IllegalArgumentException.class, () -> repository.findAllKeyset(Sort.by("id"), 0));
    }

    @Test
    void keysetRejectsNullNextKeyBeforeReturningIt() {
        insertItems();
        assertThrows(IllegalStateException.class,
                () -> repository.findAllKeyset(Sort.desc("groupName").thenAsc("id"), 1));
    }

    @Test
    void sortAcceptsColumnNames() {
        insertItems();
        repository.update("group_name = ? where id = ?", "z", 5L);

        assertEquals(List.of(5L, 3L, 4L, 1L, 2L), ids(repository.findAll(Sort.desc("group_name").thenAsc("id"))));
        assertEquals(ids(repository.findAll(Sort.desc("groupName").thenAsc("id"))),
                ids(repository.findAll(Sort.desc("group_name").thenAsc("id"))));

        var first = repository.findAllKeyset(Sort.by("group_name").thenAsc("id"), 2);
        assertEquals(List.of(1L, 2L), ids(first.items()));
        var second = repository.findAllKeyset(Sort.by("group_name").thenAsc("id"), first.nextKey(), 2);
        assertEquals(List.of(3L, 4L), ids(second.items()));
    }

    @Test
    void rejectsUnknownSortProperty() {
        assertThrows(IllegalArgumentException.class, () -> repository.findAll(Sort.by("name; drop table repo_item")));
        assertThrows(IllegalArgumentException.class, () -> repository.findAll(Sort.by("nope")));
    }

    @Test
    void distinctRemovesRowsRepeatedByJoins() {
        var a = new Item(1L, "a", 1, null);
        var b = new Item(2L, "b", 2, null);

        assertEquals(List.of(a, b), repository.distinct(List.of(a, a, b, a, b)));
        assertEquals(List.of(a, b), repository.distinct(List.of(a, new Item(3L, "a", 9, null), b), Item::name));
    }

    @Test
    void joinReturnsDuplicatesThatDistinctRemoves() {
        insertItems();
        var rows = repository.joined();
        assertEquals(4, rows.size());
        assertEquals(List.of(1L, 2L), ids(repository.distinct(rows)));
    }

    @Test
    void searchLeavesOutClausesWithoutValue() {
        insertItems();

        var clauses = List.of("amount >= :amount", "group_name = :groupName");
        assertEquals(List.of(1L, 2L), ids(repository.search(clauses, new ItemCriteria(null, "x"))));
        assertEquals(List.of(1L, 2L), ids(repository.search(List.of("group_name = :groupName"), new ItemCriteria(null, "x"))));
        assertEquals(List.of(2L, 3L), ids(repository.search(List.of("amount"), new ItemCriteria(20, null))));
        assertEquals(List.of(2L, 3L, 4L, 5L), ids(repository.search(clauses, new ItemCriteria(20, null))));
        assertEquals(List.of(1L, 2L, 3L, 4L, 5L), ids(repository.search(clauses, new ItemCriteria(null, null))));
        assertEquals(List.of(1L, 2L, 3L, 4L, 5L), ids(repository.search(List.of(), new ItemCriteria(20, "x"))));
        assertTrue(repository.search(List.of("amount > :amount"), new ItemCriteria(99, null)).isEmpty());
    }

    @Test
    void searchBindsDtoValuesInOrderAndDropsPartialClauses() {
        insertItems();

        var clauses = List.of("amount between :minimum and :maximum", "group_name = :groupName");
        assertEquals(List.of(2L), ids(repository.search(clauses, new RangeCriteria(20, 20, "x"))));
        assertEquals(List.of(1L, 2L), ids(repository.search(clauses, new RangeCriteria(null, 20, "x"))));
        assertEquals(List.of(1L, 2L, 3L, 4L, 5L), ids(repository.search(
                List.of("amount >= :amount and group_name = :groupName"),
                new ItemCriteria(null, "x"))));
    }

    @Test
    void searchWithSortAndPage() {
        insertItems();

        var clauses = List.of("amount >= :amount");
        var criteria = new ItemCriteria(20, null);
        assertEquals(List.of("e", "c", "b", "a"), names(repository.search(clauses, criteria, Sort.desc("name"))));

        var first = repository.search(clauses, criteria, Sort.by("name"), Page.of(0, 3));
        assertEquals(List.of("a", "b", "c"), names(first.items()));
        assertTrue(first.hasNext());
        var second = repository.search(clauses, criteria, Sort.by("name"), Page.of(1, 3));
        assertEquals(List.of("e"), names(second.items()));
        assertFalse(second.hasNext());
        assertTrue(QueryCapture.sql.endsWith(" where (amount >= ?) order by name asc limit ? offset ?"));
    }

    @Test
    void searchAsOtherType() {
        insertItems();

        var clauses = List.of("amount = :amount");
        var criteria = new ItemCriteria(20, null);
        var summaries = repository.search(clauses, criteria, Sort.by("id"), ItemSummary.class);
        assertEquals(List.of(new ItemSummary(2L, "a"), new ItemSummary(3L, "c")), summaries);
        assertEquals(2, repository.search(clauses, criteria, ItemSummary.class).size());
        assertEquals(2, repository.search(clauses, criteria, Item.class).size());
        assertEquals(4, repository.search(List.of("amount", "group_name = :groupName"), new ItemCriteria(30, "x"),
                QueryOperator.OR, Sort.by("id"), ItemSummary.class).size());
    }

    @Test
    void projectionsSelectOnlyRequestedColumnsForFindAndSearch() {
        insertItems();
        assertEquals(new NameSummary("d"), repository.findById(1L, NameSummary.class).orElseThrow());
        assertEquals("select name from repo_item where id = ?", QueryCapture.sql);
        assertEquals(5, repository.findAll(NameSummary.class).size());
        assertEquals("select name from repo_item", QueryCapture.sql);
        assertEquals(5, repository.findAll(Sort.by("id"), NameSummary.class).size());
        assertEquals(1, repository.findAll(Page.of(0, 1), NameSummary.class).items().size());
        assertEquals(List.of(new NameSummary("a"), new NameSummary("b")),
                repository.findAll(Sort.by("name"), Page.of(0, 2), NameSummary.class).items());
        assertEquals("select name from repo_item order by name asc limit ? offset ?", QueryCapture.sql);
        assertEquals(List.of(new GroupSummary("x")),
                repository.search(List.of("amount = :amount"), new ItemCriteria(20, null), Sort.by("id"),
                        Page.of(0, 1), GroupSummary.class).items());
        assertEquals("select group_name from repo_item where (amount = ?) order by id asc limit ? offset ?", QueryCapture.sql);
    }

    @Test
    void projectionSearchAndUnmappedTableColumnUseNarrowSql() {
        insertItems();
        jdbc.query().update("update repo_item set extra = 'extra' where id = 1").run();
        assertEquals(List.of(new ExtraSummary("extra")),
                repository.search(List.of("id = :id"), new DynamicQueryId(1L), ExtraSummary.class));
        assertEquals("select extra from repo_item where (id = ?)", QueryCapture.sql);
        assertEquals(List.of(new GroupSummary("x")),
                repository.search(new DynamicQuery().selectClauses("id").params(1L), GroupSummary.class));
        assertEquals("select group_name from repo_item where id = ?", QueryCapture.sql);
        assertEquals(1, repository.search(new DynamicQuery().selectClauses("amount").params(20),
                Sort.by("id"), Page.of(0, 1), NameSummary.class).items().size());
        assertEquals("select name from repo_item where amount = ? order by id asc limit ? offset ?", QueryCapture.sql);
        assertEquals(List.of(new NameSummary("c")), repository.search(
                new DynamicQuery().selectClauses("amount").params(20), Sort.by("id"), Page.of(1, 1),
                NameSummary.class).items());
    }

    @Test
    void keysetProjectionKeepsCursorFieldsOutOfDto() {
        insertItems();
        var order = Sort.desc("amount").thenAsc("id");
        var first = repository.findAllKeyset(order, 2, NameSummary.class);
        assertEquals(List.of(new NameSummary("b"), new NameSummary("e")), first.items());
        assertEquals(Map.of("amount", 30, "id", 5L), first.nextKey());
        assertEquals("select name, amount, id from repo_item order by amount desc, id asc", QueryCapture.sql);
        var second = repository.findAllKeyset(order, first.nextKey(), 2, NameSummary.class);
        assertEquals(List.of(new NameSummary("a"), new NameSummary("c")), second.items());
        assertEquals(Map.of("amount", 20, "id", 3L), second.nextKey());
        assertThrows(IllegalStateException.class,
                () -> repository.findAllKeyset(Sort.desc("groupName").thenAsc("id"), 1, NameSummary.class));
    }

    @Test
    void keysetProjectionDoesNotConstructPartiallyLoadedEntity() {
        insertItems();
        var page = strictRepository.findAllKeyset(Sort.by("id"), 2, ExtraSummary.class);
        assertEquals(2, page.items().size());
        assertEquals(Map.of("id", 2L), page.nextKey());
        assertEquals("select extra, id from repo_item order by id asc", QueryCapture.sql);
    }

    @Test
    void manualJoinProjectionMatchesColumnAliases() {
        insertItems();
        var row = jdbc.query().select("select a.name as a, b.name as b, b.id as id from repo_item a "
                + "join repo_item b on a.id = b.id where a.id = 1")
                .singleResult(objectMappers.forClass(JoinedSummary.class));
        assertEquals(new JoinedSummary("d", "d", 1L), row);
    }

    @Test
    void searchSupportsOrAndReportsInvalidCriteriaFields() {
        insertItems();
        var clauses = List.of("amount >= :amount", "group_name = :groupName");
        var criteria = new ItemCriteria(30, "x");

        assertEquals(List.of(1L, 2L, 4L, 5L), ids(repository.search(clauses, criteria, QueryOperator.OR)));
        assertThrows(IllegalArgumentException.class,
                () -> repository.search(List.of("amount = :missing"), criteria));
        assertThrows(IllegalArgumentException.class, () -> repository.search(List.of("missing"), criteria));
        assertEquals(List.of(4L, 5L),
                ids(repository.search(List.of("amount between :amount and :amount"), criteria)));
        assertThrows(IllegalArgumentException.class,
                () -> repository.search(clauses, criteria, QueryOperator.COMMA));
        assertThrows(IllegalArgumentException.class, () -> repository.search(null, criteria));
        assertThrows(IllegalArgumentException.class, () -> repository.search(clauses, (ItemCriteria) null));
        assertThrows(IllegalArgumentException.class,
                () -> repository.search(java.util.Arrays.asList("amount", null), criteria));
    }

    @Test
    void mapAndJsonObjectProjectionsUseCamelCaseKeys() {
        insertItems();

        var row = repository.findById(2L, Map.class).orElseThrow();
        assertEquals(Map.of("id", 2L, "name", "a", "amount", 20, "groupName", "x"), row);

        var json = repository.findById(2L, JsonObject.class).orElseThrow();
        assertEquals(new JsonObject().put("id", 2L).put("name", "a").put("amount", 20).put("groupName", "x"), json);

        assertEquals(5, repository.findAll(Sort.by("id"), Map.class).size());
        assertEquals(List.of(4L, 5L),
                repository.search(List.of("amount = :amount"), new ItemCriteria(30, null), Sort.by("id"), JsonObject.class)
                        .stream().map(item -> item.getLong("id")).toList());
    }

    @Test
    void mapProjectionsWorkWithKeysetPaging() {
        insertItems();
        var slice = repository.findAllKeyset(Sort.by("id"), 2, Map.class);
        assertEquals(List.of(1L, 2L), slice.items().stream().map(row -> row.get("id")).toList());
        assertEquals("x", slice.items().getFirst().get("groupName"));
        assertEquals(Map.of("id", 2L), slice.nextKey());

        var next = repository.findAllKeyset(Sort.by("id"), slice.nextKey(), 2, JsonObject.class);
        assertEquals(List.of(3L, 4L), next.items().stream().map(row -> row.getLong("id")).toList());
    }

    @Test
    void mapAndJsonObjectCanBeUsedAsSearchCriteria() {
        insertItems();
        assertEquals(List.of(4L, 5L), ids(repository.search(List.of("amount = :amount"), Map.of("amount", 30))));
        assertEquals(List.of(2L, 3L),
                ids(repository.search(List.of("amount = :amount"), new JsonObject().put("amount", 20))));
    }

    @Test
    void dynamicQuerySearchStillWorks() {
        insertItems();
        assertEquals(List.of(2L, 3L), ids(repository.search(new DynamicQuery()
                .selectClauses("amount = :amount")
                .params(20))));
    }

    @Test
    void searchBindsCriteriaByNameNotFieldOrder() {
        insertItems();
        var criteria = new ItemCriteria(null, "x");
        assertEquals(List.of(1L, 2L), ids(repository.search(
                List.of("group_name = :groupName", "amount = :amount"), criteria)));
    }

    @Test
    void countByWithDynamicQuery() {
        insertItems();

        // Count all rows
        assertEquals(5, repository.countBy(new DynamicQuery()));

        // Count with single clause - explicit column name and parameter
        var query1 = new DynamicQuery()
                .selectClauses("group_name = :groupName")
                .paramsFromDto(new ItemCriteria(null, "x"));
        assertEquals(2, repository.countBy(query1));

        // Count with another single clause - amount
        var query2 = new DynamicQuery()
                .selectClauses("amount = :amount")
                .paramsFromDto(new ItemCriteria(20, null));
        assertEquals(2, repository.countBy(query2));

        // Count with multiple clauses (AND operator)
        var query3 = new DynamicQuery()
                .selectClauses("amount = :amount", "group_name = :groupName")
                .paramsFromDto(new ItemCriteria(20, "x"));
        assertEquals(1, repository.countBy(query3));

        // Count with no matches
        var query4 = new DynamicQuery()
                .selectClauses("amount = :amount")
                .paramsFromDto(new ItemCriteria(99, null));
        assertEquals(0, repository.countBy(query4));
    }

    @Test
    void countByWithMapParams() {
        insertItems();

        var params = new HashMap<String, Object>();
        params.put("amount", 20);
        params.put("groupName", null);
        var query = new DynamicQuery()
                .selectClauses("amount = :amount", "group_name = :groupName")
                .paramsFromDto(params);
        // null entries skip their clause
        assertEquals(2, repository.countBy(query));

        params.put("groupName", "x");
        assertEquals(1, repository.countBy(new DynamicQuery()
                .selectClauses("amount = :amount", "group_name = :groupName")
                .paramsFromDto(params)));
    }

    @Test
    void deleteByCondition() {
        insertItems();

        assertEquals(1, repository.deleteBy("amount = ? and group_name = ?", 30, "y").affectedRows());
        assertEquals(1, repository.deleteBy("group_name is null").affectedRows());
        assertEquals(List.of(1L, 2L, 3L), ids(repository.findAll()));

        assertEquals(0, repository.deleteBy("amount > ?", 99).affectedRows());
        assertEquals(3, repository.deleteBy("amount > ? or id = ?", 15, 1L).affectedRows());
        assertEquals(0, repository.count());
    }

    @Test
    void deleteByRequiresCondition() {
        insertItems();

        assertThrows(IllegalArgumentException.class, () -> repository.deleteBy(null));
        assertThrows(IllegalArgumentException.class, () -> repository.deleteBy("  "));
        assertEquals(5, repository.count());
    }

    @Test
    void findByCondition() {
        insertItems();

        assertEquals(List.of(3L, 4L), ids(repository.findBy("amount > ? and group_name = ?", 15, "y")));
        assertEquals(List.of(5L), ids(repository.findBy("group_name is null")));
        assertEquals(List.of(1L, 4L, 5L), ids(repository.findBy(Sort.by("id"), "amount = ? or id = ?", 30, 1L)));
        assertEquals(List.of(), repository.findBy("amount > ?", 99));
        assertEquals(5, repository.count());
    }

    @Test
    void findByWithSortAndProjection() {
        insertItems();

        assertEquals(List.of("a", "c"), names(repository.findBy(Sort.by("name"), "amount = ?", 20)));
        assertEquals(List.of(new NameSummary("c"), new NameSummary("a")),
                repository.findBy(Sort.desc("name"), NameSummary.class, "amount = ?", 20));
        assertEquals("select name from repo_item where amount = ? order by name desc", QueryCapture.sql);
        assertEquals(2, repository.findBy(NameSummary.class, "amount = ?", 20).size());
        assertEquals(List.of(new ItemSummary(2L, "a"), new ItemSummary(3L, "c")),
                repository.findBy(Sort.by("id"), ItemSummary.class, "amount = ?", 20));
    }

    @Test
    void findByRequiresCondition() {
        insertItems();

        assertThrows(IllegalArgumentException.class, () -> repository.findBy(null));
        assertThrows(IllegalArgumentException.class, () -> repository.findBy("  "));
        assertThrows(IllegalArgumentException.class, () -> repository.findBy(Sort.by("id"), NameSummary.class, ""));
    }

    private static List<Long> ids(List<Item> items) {
        return items.stream().map(Item::id).toList();
    }

    private static List<String> names(List<Item> items) {
        return items.stream().map(Item::name).toList();
    }

    public record Item(Long id, String name, Integer amount, String groupName) {
    }

    public record ItemSummary(Long id, String name) {
    }

    public record NameSummary(String name) {
    }

    public record GroupSummary(String groupName) {
    }

    public record ExtraSummary(String extra) {
    }

    public record JoinedSummary(String a, String b, Long id) {
    }

    public record DynamicQueryId(Long id) {
    }

    public record NewItem(Long id, String name, Integer amount, String groupName) {
    }

    public record ItemCriteria(Integer amount, String groupName) {
    }

    public record RangeCriteria(Integer minimum, Integer maximum, String groupName) {
    }

    public record ItemChange(Long id, String name, Integer amount) {
    }

    public record ItemPatch(String name, Integer amount) {
    }

    public record Thing(UUID id, String name) {
    }

    public record StrictItem(long id, String name) {
        public StrictItem {
            Objects.requireNonNull(name);
        }
    }

    public record NewThing(String name) {
    }

    @ApplicationScoped
    public static class QueryCapture {
        static volatile String sql;

        @Produces
        @Singleton
        @Unremovable
        AfterQueryListener listener() {
            return details -> sql = details.sql();
        }
    }

    @ApplicationScoped
    public static class ThingRepository extends FluentRepository<Thing, UUID> {

        public ThingRepository() {
            super("repo_thing", "id");
        }
    }

    @ApplicationScoped
    public static class StrictRepository extends FluentRepository<StrictItem, Long> {
        public StrictRepository() {
            super("repo_item", "id");
        }
    }

    @ApplicationScoped
    public static class ItemRepository extends FluentRepository<Item, Long> {

        public ItemRepository() {
            super("repo_item", "id");
        }

        public List<Item> joined() {
            return query().select("select i.* from repo_item i join repo_item j on j.group_name = i.group_name "
                    + "where i.group_name = 'x' order by i.id").listResult(mapper());
        }
    }
}
