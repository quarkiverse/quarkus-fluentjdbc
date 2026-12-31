package io.quarkiverse.fluentjdbc.runtime.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import io.quarkiverse.fluentjdbc.runtime.DtoReaderRegistry;
import io.quarkiverse.fluentjdbc.runtime.GeneratedDtoReader;

class DynamicQueryTest {

    record SearchParams(String name, Integer age, String city) {
    }

    record NameOnly(String name) {
    }

    private static final GeneratedDtoReader<SearchParams> SEARCH_PARAMS_READER = new GeneratedDtoReader<>() {
        @Override
        public Class<SearchParams> type() {
            return SearchParams.class;
        }

        @Override
        public String[] fieldNames() {
            return new String[] { "name", "age", "city" };
        }

        @Override
        public Object[] values(SearchParams dto) {
            return new Object[] { dto.name(), dto.age(), dto.city() };
        }
    };

    private static final GeneratedDtoReader<NameOnly> NAME_ONLY_READER = new GeneratedDtoReader<>() {
        @Override
        public Class<NameOnly> type() {
            return NameOnly.class;
        }

        @Override
        public String[] fieldNames() {
            return new String[] { "name" };
        }

        @Override
        public Object[] values(NameOnly dto) {
            return new Object[] { dto.name() };
        }
    };

    // the readers that the build generates for the DTOs
    @BeforeAll
    static void registerReaders() {
        DtoReaderRegistry.register(SearchParams.class, SEARCH_PARAMS_READER);
        DtoReaderRegistry.register(NameOnly.class, NAME_ONLY_READER);
    }

    @AfterAll
    static void unregisterReaders() {
        DtoReaderRegistry.unregister(SearchParams.class, SEARCH_PARAMS_READER);
        DtoReaderRegistry.unregister(NameOnly.class, NAME_ONLY_READER);
    }

    // -------------------------------------------------------------------------
    // selectClauses + params
    // -------------------------------------------------------------------------

    @Nested
    class SelectWithParams {

        @Test
        void shorthandAssignment() {
            var result = new DynamicQuery()
                    .selectClauses("name", "age > :age") // should generate name = :name internally
                    .params("Alice", 18)
                    .withWhere()
                    .build();

            assertThat(result.query()).isEqualTo(" where name = ? and (age > ?)");
            assertThat(result.parameters()).containsExactly("Alice", 18);
        }

        @Test
        void multipleParamsOneStatement_allPresent() {
            var result = new DynamicQuery()
                    .selectClauses("name", "age between :start and :end")
                    .params("john", 1, 30)
                    .withWhere()
                    .build();

            assertThat(result.query()).isEqualTo(" where name = ? and (age between ? and ?)");
            assertThat(result.parameters()).containsExactly("john", 1, 30);
        }

        @Test
        void multipleParamsOneStatement_oneNull_clauseExcluded() {
            var result = new DynamicQuery()
                    .selectClauses("age between :start and :end")
                    .params(1, null)
                    .withWhere()
                    .build();

            assertThat(result.query()).isBlank();
            assertThat(result.parameters()).isEmpty();
        }

        @Test
        void missingParametersAreReported() {
            assertThatThrownBy(() -> new DynamicQuery()
                    .selectClauses("age between :start and :end")
                    .params(18)
                    .build())
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Not enough parameters");
        }

        @Test
        void ignoresPlaceholdersInEscapeStringsAndNestedComments() {
            var result = new DynamicQuery()
                    .selectClauses("name = :name and note = E'it\\'s :ignored' /* outer /* :nested */ :ignored */")
                    .paramsFromDto(new NameOnly("Alice"))
                    .build();

            assertThat(result.query()).isEqualTo("(name = ? and note = E'it\\'s :ignored' /* outer /* :nested */ :ignored */)");
            assertThat(result.parameters()).containsExactly("Alice");
        }

        @Test
        void rejectsUnterminatedQuotesAndComments() {
            for (var clause : new String[] { "name = :name and note = 'oops", "name = :name /* oops",
                    "name = :name and note = $tag$oops" }) {
                assertThatThrownBy(() -> new DynamicQuery()
                        .selectClauses(clause)
                        .params("Alice")
                        .build())
                        .isInstanceOf(IllegalArgumentException.class)
                        .hasMessageContaining("Unterminated");
            }
        }

        @Test
        void complexStatements() {
            var result = new DynamicQuery()
                    .selectClauses("lower(name) = lower(:name)", "age is not null and age > :age")
                    .params("Alice", 18)
                    .withWhere()
                    .build();

            assertThat(result.query()).isEqualTo(" where (lower(name) = lower(?)) and (age is not null and age > ?)");
            assertThat(result.parameters()).containsExactly("Alice", 18);
        }

        @Test
        void allParamsPresent_includesAllClauses() {
            var result = new DynamicQuery()
                    .selectClauses("name = :name", "age > :age")
                    .params("Alice", 18)
                    .withWhere()
                    .build();

            assertThat(result.query()).isEqualTo(" where (name = ?) and (age > ?)");
            assertThat(result.parameters()).containsExactly("Alice", 18);
        }

        @Test
        void firstParamNull_firstClauseExcluded() {
            var result = new DynamicQuery()
                    .selectClauses("name = :name", "age > :age")
                    .params(null, 18)
                    .withWhere()
                    .build();

            assertThat(result.query()).isEqualTo(" where (age > ?)");
            assertThat(result.parameters()).containsExactly(18);
        }

        @Test
        void lastParamNull_lastClauseExcluded() {
            var result = new DynamicQuery()
                    .selectClauses("name = :name", "age > :age")
                    .params("Alice", null)
                    .withWhere()
                    .build();

            assertThat(result.query()).isEqualTo(" where (name = ?)");
            assertThat(result.parameters()).containsExactly("Alice");
        }

        @Test
        void middleParamNull_middleClauseExcluded() {
            var result = new DynamicQuery()
                    .selectClauses("name = :name", "age > :age", "city = :city")
                    .params("Alice", null, "Berlin")
                    .withWhere()
                    .build();

            assertThat(result.query()).isEqualTo(" where (name = ?) and (city = ?)");
            assertThat(result.parameters()).containsExactly("Alice", "Berlin");
        }

        @Test
        void allParamsNull_producesEmptyQuery() {
            var result = new DynamicQuery()
                    .selectClauses("name = :name", "age > :age")
                    .params(null, null)
                    .withWhere()
                    .build();

            assertThat(result.query()).isBlank();
            assertThat(result.parameters()).isEmpty();
        }

        @Test
        void noClauses_producesEmptyQuery() {
            var result = new DynamicQuery()
                    .selectClauses()
                    .build();

            assertThat(result.query()).isBlank();
        }

        @Test
        void singleClause_nonNull_included() {
            var result = new DynamicQuery()
                    .selectClauses("name = :name")
                    .params("Alice")
                    .withWhere()
                    .build();

            assertThat(result.query()).isEqualTo(" where (name = ?)");
        }

        @Test
        void singleClause_null_producesEmptyQuery() {
            var result = new DynamicQuery()
                    .selectClauses("name = :name")
                    .params((Object) null)
                    .build();

            assertThat(result.query()).isBlank();
        }

        @Test
        void orOperator_joinsClausesWithOr() {
            var result = new DynamicQuery()
                    .selectClauses("name = :name", "age > :age")
                    .params("Alice", 18)
                    .operator(QueryOperator.OR)
                    .withWhere()
                    .build();

            assertThat(result.query()).isEqualTo(" where (name = ?) or (age > ?)");
        }

        @Test
        void withoutWhere_producesConditionOnly() {
            var result = new DynamicQuery()
                    .selectClauses("name = :name", "age > :age")
                    .params("Alice", 18)
                    .build();

            assertThat(result.query()).isEqualTo("(name = ?) and (age > ?)");
        }
    }

    // -------------------------------------------------------------------------
    // Unnamed clauses (bare field names)
    // -------------------------------------------------------------------------

    @Nested
    class UnnamedClauses {

        @Test
        void numberedNamer_expandsToEqualityWithNumberedParam() {
            var result = new DynamicQuery()
                    .selectClauses("name")
                    .params("Alice")
                    .paramNamer(QueryParamNamer.NUMBERED)
                    .withWhere()
                    .build();

            assertThat(result.query()).isEqualTo(" where name = ?1");
            assertThat(result.parameters()).containsExactly("Alice");
        }

        @Test
        void namedNamer_expandsToNamedParam() {
            var result = new DynamicQuery()
                    .selectClauses("name")
                    .params("Alice")
                    .paramNamer(QueryParamNamer.NAMED)
                    .withWhere()
                    .build();

            assertThat(result.query()).isEqualTo(" where name = :name");
        }

        @Test
        void unnumberedNamer_expandsToPlaceholder() {
            var result = new DynamicQuery()
                    .selectClauses("name")
                    .params("Alice")
                    .paramNamer(QueryParamNamer.UNNUMBERED)
                    .withWhere()
                    .build();

            assertThat(result.query()).isEqualTo(" where name = ?");
        }

        @Test
        void nullParam_unnamedClauseExcluded() {
            var result = new DynamicQuery()
                    .selectClauses("name")
                    .params((Object) null)
                    .build();

            assertThat(result.query()).isBlank();
        }

        @Test
        void mixedUnnamedAndNamedClauses_useJdbcPlaceholders() {
            var result = new DynamicQuery()
                    .selectClauses("name", "age > :age")
                    .params("Alice", 18)
                    .withWhere()
                    .build();

            assertThat(result.query()).isEqualTo(" where name = ? and (age > ?)");
        }
    }

    // -------------------------------------------------------------------------
    // Param namer variations on full expressions
    // -------------------------------------------------------------------------

    @Nested
    class ParamNamerVariations {

        @Test
        void numbered_replacesPlaceholderWithNumber() {
            var result = new DynamicQuery()
                    .selectClauses("age > :age")
                    .params(18)
                    .paramNamer(QueryParamNamer.NUMBERED)
                    .withWhere()
                    .build();

            assertThat(result.query()).isEqualTo(" where (age > ?1)");
        }

        @Test
        void named_keepsExpressionAsIs() {
            var result = new DynamicQuery()
                    .selectClauses("age > :age")
                    .params(18)
                    .paramNamer(QueryParamNamer.NAMED)
                    .withWhere()
                    .build();

            assertThat(result.query()).isEqualTo(" where (age > :age)");
        }

        @Test
        void unnumbered_replacesPlaceholderWithQuestionMark() {
            var result = new DynamicQuery()
                    .selectClauses("age > :age")
                    .params(18)
                    .paramNamer(QueryParamNamer.UNNUMBERED)
                    .withWhere()
                    .build();

            assertThat(result.query()).isEqualTo(" where (age > ?)");
        }

        @Test
        void multipleParams_numberedSequentially() {
            var result = new DynamicQuery()
                    .selectClauses("name = :name", "age > :age", "city = :city")
                    .params("Alice", 18, "Berlin")
                    .paramNamer(QueryParamNamer.NUMBERED)
                    .withWhere()
                    .build();

            assertThat(result.query()).isEqualTo(" where (name = ?1) and (age > ?2) and (city = ?3)");
        }

        @Test
        void postgresCast_isNotTreatedAsParameter() {
            var result = new DynamicQuery()
                    .selectClauses("created_at::date = :day")
                    .params("2024-01-01")
                    .withWhere()
                    .build();

            assertThat(result.query()).isEqualTo(" where (created_at::date = ?)");
            assertThat(result.parameters()).containsExactly("2024-01-01");
        }
    }

    // -------------------------------------------------------------------------
    // paramsFromDto
    // -------------------------------------------------------------------------

    @Nested
    class ParamsFromDto {

        @Test
        void clauseOrderDiffersFromDtoOrder_valuesFollowClauseOrder() {
            var dto = new SearchParams("Alice", 18, "Berlin");

            var result = new DynamicQuery()
                    .selectClauses("city = :city", "name = :name", "age = :age")
                    .paramsFromDto(dto)
                    .withWhere()
                    .build();

            assertThat(result.query()).isEqualTo(" where (city = ?) and (name = ?) and (age = ?)");
            assertThat(result.parameters()).containsExactly("Berlin", "Alice", 18);
        }

        @Test
        void allFieldsPresent_includesAllClauses() {
            var dto = new SearchParams("Alice", 18, "Berlin");

            var result = new DynamicQuery()
                    .selectClauses("name = :name", "age = :age", "city = :city")
                    .paramsFromDto(dto)
                    .withWhere()
                    .build();

            assertThat(result.query()).isEqualTo(" where (name = ?) and (age = ?) and (city = ?)");
            assertThat(result.parameters()).containsExactly("Alice", 18, "Berlin");
        }

        @Test
        void nullFieldInDto_correspondingClauseExcluded() {
            var dto = new SearchParams("Alice", null, "Berlin");

            var result = new DynamicQuery()
                    .selectClauses("name = :name", "age = :age", "city = :city")
                    .paramsFromDto(dto)
                    .withWhere()
                    .build();

            assertThat(result.query()).isEqualTo(" where (name = ?) and (city = ?)");
            assertThat(result.parameters()).containsExactly("Alice", "Berlin");
        }

        @Test
        void allFieldsNull_producesEmptyQuery() {
            var dto = new SearchParams(null, null, null);

            var result = new DynamicQuery()
                    .selectClauses("name = :name", "age = :age", "city = :city")
                    .paramsFromDto(dto)
                    .build();

            assertThat(result.query()).isBlank();
            assertThat(result.parameters()).isEmpty();
        }

        @Test
        void nameFilter_excludesFilteredFields() {
            var dto = new SearchParams("Alice", 18, "Berlin");

            var result = new DynamicQuery()
                    .selectClauses("name = :name", "age is not null and age > :age")
                    .paramsFromDto(dto, field -> !field.equals("age"))
                    .withWhere()
                    .build();

            assertThat(result.query()).isEqualTo(" where (name = ?)");
            assertThat(result.parameters()).containsExactly("Alice");
        }

        @Test
        void otherParams_appendedAfterDtoParams() {
            var dto = new NameOnly("Alice");

            var result = new DynamicQuery()
                    .selectClauses("name = :name", "id = :id")
                    .paramsFromDto(dto, 42L)
                    .withWhere()
                    .build();

            assertThat(result.query()).isEqualTo(" where (name = ?) and (id = ?)");
            assertThat(result.parameters()).containsExactly("Alice", 42L);
        }

        @Test
        void matchesNamesRatherThanDtoOrderAndSupportsRepeatedNames() {
            var result = new DynamicQuery()
                    .selectClauses("city = :city", "name = :name or alternate_name = :name", "age = :age")
                    .paramsFromDto(new SearchParams("Alice", null, "Berlin"))
                    .build();

            assertThat(result.query()).isEqualTo("(city = ?) and (name = ? or alternate_name = ?)");
            assertThat(result.parameters()).containsExactly("Berlin", "Alice", "Alice");
        }

        @Test
        void ignoresColonsInSqlLiteralsCommentsAndCasts() {
            var result = new DynamicQuery()
                    .selectClauses("name = :name and ':ignored' <> '' and now()::timestamp > :date /* :ignored */")
                    .paramsFromDto(new NameOnly("Alice"), "2026-01-01")
                    .build();

            assertThat(result.query()).isEqualTo("(name = ? and ':ignored' <> '' and now()::timestamp > ? /* :ignored */)");
            assertThat(result.parameters()).containsExactly("Alice", "2026-01-01");
        }

        @Test
        void buildingDoesNotMutateTheBuilderOrPreviousResults() {
            var query = new DynamicQuery().selectClauses("name", "age").params("Alice", null);
            var first = query.build();
            var second = query.build();
            query.params("later");

            assertThat(first).isEqualTo(second);
            assertThat(first.parameters()).containsExactly("Alice");
            assertThatThrownBy(() -> first.parameters().add("other")).isInstanceOf(UnsupportedOperationException.class);
        }
    }

    // -------------------------------------------------------------------------
    // updateClauses
    // -------------------------------------------------------------------------

    @Nested
    class UpdateClauses {

        @Test
        void allParamsPresent_generatesSetClause() {
            var result = new DynamicQuery()
                    .updateClauses("name = :name", "age = :age")
                    .params("Alice", 25)
                    .build();

            assertThat(result.query()).isEqualTo("SET name = ?, age = ?");
            assertThat(result.parameters()).containsExactly("Alice", 25);
        }

        @Test
        void nullParam_excludedFromSetClause() {
            var result = new DynamicQuery()
                    .updateClauses("name = :name", "age = :age")
                    .params("Alice", null)
                    .build();

            assertThat(result.query()).isEqualTo("SET name = ?");
            assertThat(result.parameters()).containsExactly("Alice");
        }

        @Test
        void withWhereClause_appendsWhereWithCorrectParamOffset() {
            var result = new DynamicQuery()
                    .updateClauses("name")
                    .where("id = :id")
                    .params("Alice", 1L)
                    .build();

            assertThat(result.query()).isEqualTo("SET name = ? WHERE id = ?");
            assertThat(result.parameters()).containsExactly("Alice", 1L);
        }

        @Test
        void nullWhereParameterMustNotProduceUnrestrictedUpdate() {
            assertThatThrownBy(() -> new DynamicQuery()
                    .updateClauses("name")
                    .where("id = :id and tenant = :tenant")
                    .params("Alice", null, "Eve")
                    .build())
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("WHERE");
        }

        @Test
        void whereUsesParametersAfterAllSetParametersIncludingNulls() {
            var result = new DynamicQuery().updateClauses("name", "age")
                    .where("id = :id and tenant = :tenant")
                    .params("Alice", null, 1L, "tenant-a")
                    .build();
            assertThat(result.query()).isEqualTo("SET name = ? WHERE id = ? and tenant = ?");
            assertThat(result.parameters()).containsExactly("Alice", 1L, "tenant-a");
        }

        @Test
        void explicitWhereParameterTakesPrecedenceOverDtoField() {
            var result = new DynamicQuery().updateClauses("name")
                    .where("age = :age")
                    .paramsFromDto(new SearchParams("Alice", 18, "Berlin"), 25)
                    .build();
            assertThat(result.query()).isEqualTo("SET name = ? WHERE age = ?");
            assertThat(result.parameters()).containsExactly("Alice", 25);
        }

        @Test
        void noParams_throwsIllegalArgumentException() {
            assertThatThrownBy(() -> new DynamicQuery()
                    .updateClauses("name = :name")
                    .build())
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("No parameters provided");
        }

        @Test
        void allParamsNullLeadingToEmptySet_throwsIllegalStateException() {
            assertThatThrownBy(() -> new DynamicQuery()
                    .updateClauses("name = :name")
                    .params((Object) null)
                    .build())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("No fields to update");
        }

        @Test
        void updateWithParamsFromDto_mapsFieldsToSetClause() {
            var dto = new SearchParams("Alice", null, "Berlin");

            var result = new DynamicQuery()
                    .updateClauses("name = :name", "age = :age", "city = :city")
                    .paramsFromDto(dto)
                    .build();

            assertThat(result.query()).isEqualTo("SET name = ?, city = ?");
            assertThat(result.parameters()).containsExactly("Alice", "Berlin");
        }
    }
}
