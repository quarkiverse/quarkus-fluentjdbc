package com.acme.fluentjdbc.controller;

import com.acme.fluentjdbc.App;
import com.acme.fluentjdbc.controller.dto.AddFruitPOST;
import com.acme.fluentjdbc.controller.dto.Farmer;
import com.acme.fluentjdbc.controller.dto.FarmerPOST;
import com.acme.fluentjdbc.controller.dto.Fruit;
import com.acme.fluentjdbc.controller.dto.FruitPOST;
import com.acme.fluentjdbc.controller.dto.FruitPUT;
import com.acme.fluentjdbc.controller.dto.FruitSummary;
import com.acme.fluentjdbc.controller.dto.SearchCriteria;
import io.quarkiverse.fluentjdbc.runtime.DtoParams;
import io.quarkiverse.fluentjdbc.runtime.repository.DynamicQuery;
import io.quarkiverse.fluentjdbc.runtime.repository.Page;
import io.quarkiverse.fluentjdbc.runtime.repository.QueryOperator;
import io.quarkiverse.fluentjdbc.runtime.repository.Slice;
import io.quarkiverse.fluentjdbc.runtime.repository.Sort;
import io.quarkus.logging.Log;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.BeanParam;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.StreamingOutput;
import jakarta.ws.rs.core.UriInfo;
import org.codejargon.fluentjdbc.api.mapper.Mappers;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;
import org.jboss.resteasy.reactive.RestResponse;
import org.postgresql.copy.CopyManager;
import org.postgresql.jdbc.PgConnection;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static jakarta.ws.rs.core.HttpHeaders.CONTENT_DISPOSITION;
import static jakarta.ws.rs.core.Response.Status.CREATED;


@Path("/fruits")
public class FruitResource {

    @Inject
    FruitRepository fruits;

    @POST
    public RestResponse<Void> save(@Valid FruitPOST fruit, @Context UriInfo uriInfo) {
        var id = UUID.randomUUID();
        this.fruits.insert(id, fruit);

        return RestResponse.created(uriInfo.getAbsolutePathBuilder().path(id.toString()).build());
    }

    @POST
    @Path("/error-handling")
    public RestResponse<Void> saveWithErrorHandler(@Valid FruitPOST fruit, @Context UriInfo uriInfo) {
        var id = UUID.randomUUID();
        this.fruits.insertBuilder(id, fruit)
                // or use the ExceptionMapper to handle all exceptions in one place
                .errorHandler((err, sql) -> {
                    switch (err.getErrorCode()) {
                        case 23505 -> new BadRequestException("Duplicate fruit name: ".formatted(fruit.name()));
                        default -> {
                            Log.errorf(err, "Database error while executing SQL: %s", sql);
                            throw new WebApplicationException("Database error", 500);
                        }
                    }
                    throw err;
                })
                .run();

        return RestResponse.created(uriInfo.getAbsolutePathBuilder().path(id.toString()).build());
    }

    @POST
    @Path("/batch")
    public RestResponse<Void> saveAll(@NotEmpty List<@Valid FruitPOST> batch) {
        // one JDBC batch per `quarkus.fluentjdbc.batch-size` rows (or `.batchSize(n)` per query), all in a single transaction
        var rows = batch.stream()
                .<Map<String, ?>>map(f -> {
                    // helper class to convert a DTO to a Map of named parameters (reflection-free)
                    var params = DtoParams.toMap(f);
                    params.put("id", UUID.randomUUID());
                    return params;
                })
                .toList();

        this.fruits.query()
                .transaction()
                .inNoResult(() -> this.fruits.query().batch(App.Queries.INSERT_FRUIT).namedParams(rows).run());

        Log.infof("%d fruits inserted in batch", rows.size());
        return RestResponse.status(CREATED);
    }

    @GET
    @Path("/search")
    public List<Fruit> search(@BeanParam @Valid SearchCriteria criteria) {
        // simple dynamic search with operators, e.g. : where calories < 200 and fiber > 50 etc.
        var clauses = List.of(
                "lower(name) like concat('%', lower(:name), '%')",
                "lower(type) = lower(:type)",
                "calories %s :calories".formatted(criteria.calOp().get().value),
                "carbohydrates %s :carbohydrates".formatted(criteria.carbOp().get().value),
                "fiber %s :fiber".formatted(criteria.fibOp().get().value),
                "sugars %s :sugars".formatted(criteria.sugOp().get().value),
                "fat %s :fat".formatted(criteria.fatOp().get().value),
                "protein %s :protein".formatted(criteria.protOp().get().value)
        );

        return this.fruits.search(clauses, criteria, Sort.by("id"));
    }

    @PUT
    @Path("/{id}")
    public RestResponse<Void> update(@RestPath UUID id, @Valid FruitPUT fruit) {
        // partial update: only the non-null fields of the DTO are set
        var count = this.fruits.updateDynamic(id, fruit).affectedRows();

        if (count > 0) {
            Log.infof("%d fruits updated", count);
        }

        return RestResponse.ok();
    }

    @GET
    @Path("/{id}")
    public Fruit findById(@RestPath UUID id) {
        return this.fruits.findById(id).orElseThrow(() -> new NotFoundException("Fruit(id=%s) not found".formatted(id)));
    }

    // projection
    @GET
    @Path("/summary")
    public List<FruitSummary> findAllSummaries() {
        return this.fruits.findAll(Sort.by("name"), FruitSummary.class);
    }

    // projection to a Map: the keys are camelCase, like the components of a record
    @GET
    @Path("/summary/map")
    @SuppressWarnings("rawtypes")
    public List<Map> findAllSummariesAsMaps() {
        return this.fruits.findAll(Sort.by("name"), Map.class);
    }

    // projection to a JsonObject, without any mapper class
    @GET
    @Path("/summary/json")
    public List<JsonObject> findAllSummariesAsJson() {
        return this.fruits.findAll(Sort.by("name"), JsonObject.class);
    }

    // a join gives a fruit for every farmer; the repository removes the duplicates
    @GET
    @Path("/with-farmers")
    public List<Fruit> findAllWithFarmers() {
        return this.fruits.findAllWithFarmers();
    }

    // iterate without loading all rows into memory
    @GET
    @Path("/iterate")
    public void iterate() {
        this.fruits.iterate(fruit -> Log.infof("%s", fruit));
    }

    // a Map as search criteria (null values are skipped) combined with a JsonObject projection
    @GET
    @Path("/search/map")
    public List<JsonObject> searchWithMap(@RestQuery String type, @RestQuery BigDecimal maxCalories) {
        var criteria = new HashMap<String, Object>();
        criteria.put("type", type);
        criteria.put("maxCalories", maxCalories);

        return this.fruits.search(List.of("lower(type) = lower(:type)", "calories <= :maxCalories"), criteria, Sort.by("name"), JsonObject.class);
    }

    // dynamic count query with a Map as search criteria (null values are skipped)
    @GET
    @Path("/count")
    public long count(@RestQuery String type, @RestQuery BigDecimal maxCalories) {
        var params = new HashMap<String, Object>();
        params.put("type", type);
        params.put("maxCalories", maxCalories);

        return this.fruits.countBy(List.of("lower(type) = lower(:type)", "calories <= :maxCalories"), params);
    }

    @GET
    @Path("/exists/{id}")
    public boolean existsById(@RestPath UUID id) {
        return this.fruits.existsById(id);
    }

    // keyset paging
    @GET
    @Path("/keyset")
    public Slice<FruitSummary> findAllKeyset(@RestQuery Optional<UUID> after, @RestQuery Optional<UUID> before,
                                             @RestQuery @Min(1) @Max(100) @DefaultValue("20") int size) {
        if (before.isPresent()) {
            return this.fruits.findAllKeysetBefore(Sort.by("id"), Map.of("id", before.get()), size, FruitSummary.class);
        }
        return this.fruits.findAllKeyset(Sort.by("id"), Map.of("id", after.get()), size, FruitSummary.class);
    }

    // dynamic searching with more finegrained controls
    @GET
    @Path("/search/dynamic")
    public List<Fruit> searchDynamic(@RestQuery BigDecimal maxCalories, @RestQuery String type) {
        var query = new DynamicQuery()
                .selectClauses("calories <= ?", "type = ?")
                .params(maxCalories, type)
                .operator(QueryOperator.OR);

        return this.fruits.search(query, Sort.by("id"));
    }

    // dynamic searching with more finegrained controls
    @GET
    @Path("/search/farmers")
    public List<Farmer> searchFarmers(@RestQuery Optional<String> name, @RestQuery Optional<String> city) {
        var dynaQuery = new DynamicQuery()
                .selectClauses("lower(name) like concat('%', ?, '%')", "lower(city) like concat('%', ?, '%')")
                .params(name.map(String::toLowerCase).orElse(null), city.map(String::toLowerCase).orElse(null))
                .withWhere()
                .build();

        return this.fruits.query()
                .select(App.Queries.SELECT_FARMER.concat(dynaQuery.query()))
                .params(dynaQuery.parameters())
                .listResult(Farmer::fromRow);
    }

    @DELETE
    @Path("/{id}")
    public RestResponse<Void> deleteById(@RestPath UUID id) {
        if (this.fruits.deleteById(id).affectedRows() == 0) {
            return RestResponse.notFound();
        }
        return RestResponse.noContent();
    }

    // paging with a Slide: the client can request a slice of data, and the server returns a slice with information about whether there are more pages available
    @GET
    public Slice<Fruit> findAll(@RestQuery @DefaultValue("0") @Min(0) int start, @RestQuery @Min(1) @Max(100) @DefaultValue("50") long size) {
        return this.fruits.findAll(Sort.by("id"), Page.of(start / (int) size, (int) size));
    }

    // switching to use native FluentJdbc from here on...
    @GET
    @Path("/farmers")
    public List<Farmer> findAllFarmers() {
        return this.fruits.query()
                .select(App.Queries.SELECT_FARMER)
                .maxRows(50L)
                .listResult(Farmer::fromRow);
    }

    @GET
    @Path("/farmers/{farmerId}/fruits")
    public List<Map<String, Object>> findFarmerFruits(@RestPath Long farmerId) {
        return this.fruits.query()
                .select("""
                        select fa.name as farmer_name, fr.name as fruit_name
                        from farmer fa
                        join fruit_farmer ff on ff.farmer_id = fa.id
                        join fruit fr on fr.id = ff.fruit_id
                        where fa.id = ?
                        order by fr.name
                        """)
                .params(farmerId)
                .listResult(Mappers.map());
    }

    // the join gives a row for every farmer of a fruit; distinct(rows, key) works on any row type, here a Map
    @GET
    @Path("/with-farmers/map")
    public List<Map<String, Object>> findAllWithFarmersAsMaps() {
        var rows = this.fruits.query()
                .select("""
                        select fr.id, fr.name
                        from fruit fr
                        join fruit_farmer ff on ff.fruit_id = fr.id
                        order by fr.name
                        """)
                .listResult(Mappers.map());

        return this.fruits.distinct(rows, row -> row.get("id"));
    }

    @POST
    @Path("/farmers")
    public RestResponse<Void> addFarmer(@Valid FarmerPOST farmer, @Context UriInfo uriInfo) {
        var id = this.fruits.query()
                .update(App.Queries.INSERT_FARMER)
                .params(farmer.name(), farmer.city(), JsonArray.of(farmer.certificates()).encode())
                .runFetchGenKeys(Mappers.singleLong())
                .firstKey();

        return RestResponse.created(uriInfo.getRequestUriBuilder().path(id.get().toString()).build());
    }

    @POST
    @Path("/farmers/fruits")
    public RestResponse<Void> addFruit(@Valid AddFruitPOST fruit) {
        var count = this.fruits.query()
                .update(App.Queries.INSERT_FRUIT_FARMER)
                .params(fruit.farmerId(), fruit.fruitId(), fruit.amount())
                .run()
                .affectedRows();

        if (count > 0) {
            Log.infof("%d fruits added for farmer(id=%d)", fruit.amount(), fruit.farmerId());
        }

        return RestResponse.ok();
    }

    @GET
    @Path("/reports")
    public List<Map<String, Object>> reports() {
        return this.fruits.query()
                .select(App.Queries.FRUIT_REPORT)
                .maxRows(50L)
                .listResult(Mappers.map());
    }

    @GET
    @Path("/export")
    @Produces("text/csv")
    public Response export() {
        StreamingOutput stream = out -> this.fruits.query().plainConnection(con -> {
            try {
                return new CopyManager(con.unwrap(PgConnection.class)).copyOut(App.Queries.EXPORT_CSV, out);
            } catch (IOException e) {
                throw new WebApplicationException(e, 500);
            }
        });

        var date = LocalDateTime.now().format(App.DATE_FORMATTER);
        return Response.ok(stream)
                .header(CONTENT_DISPOSITION, "attachment; filename=\"fruits_export_%s.csv\"".formatted(date))
                .build();
    }
}
