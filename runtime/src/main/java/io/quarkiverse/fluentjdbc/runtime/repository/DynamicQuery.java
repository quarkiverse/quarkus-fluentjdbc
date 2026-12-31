package io.quarkiverse.fluentjdbc.runtime.repository;

import static io.quarkiverse.fluentjdbc.runtime.repository.QueryOperator.AND;
import static io.quarkiverse.fluentjdbc.runtime.repository.QueryOperator.COMMA;
import static io.quarkiverse.fluentjdbc.runtime.repository.QueryParamNamer.UNNUMBERED;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Pattern;

import io.quarkiverse.fluentjdbc.runtime.DtoParam;
import io.quarkiverse.fluentjdbc.runtime.DtoParams;
import io.quarkus.runtime.annotations.RegisterForReflection;

/**
 * Builds conditional SQL fragments. Instances are mutable and must not be shared between threads.
 */
@RegisterForReflection
public class DynamicQuery {

    private static final Pattern FIELD_NAME = Pattern.compile("\\w+");

    protected final List<Object> parameters = new ArrayList<>();
    protected String[] clauses;
    protected QueryOperator operator = AND;
    protected QueryParamNamer paramNamer = UNNUMBERED;
    protected boolean includeWhereKeyword = false;
    private Map<String, Object> dtoParameters;

    public DynamicQuery selectClauses(String... clauses) {
        this.clauses = clauses.clone();
        return this;
    }

    public UpdateQuery updateClauses(String... clauses) {
        return new UpdateQuery(clauses);
    }

    public DynamicQuery params(Object... params) {
        this.parameters.addAll(Arrays.asList(params));
        return this;
    }

    public DynamicQuery paramsFromDto(@DtoParam Object dto, Object... otherParams) {
        return paramsFromDto(dto, name -> true, otherParams);
    }

    /**
     * Replaces the current parameters with DTO fields and additional positional parameters. Named parameters are matched
     * by field name, not field order. Additional parameters supply placeholders not present in the DTO.
     */
    public DynamicQuery paramsFromDto(@DtoParam Object dto, Predicate<String> nameFilter, Object... otherParams) {
        this.parameters.clear();
        this.dtoParameters = new LinkedHashMap<>();
        DtoParams.toMap(dto).forEach((name, value) -> this.dtoParameters.put(name, nameFilter.test(name) ? value : null));
        Collections.addAll(this.parameters, otherParams);
        return this;
    }

    public DynamicQuery paramNamer(QueryParamNamer paramNamer) {
        this.paramNamer = paramNamer;
        return this;
    }

    public DynamicQuery operator(QueryOperator op) {
        this.operator = op;
        return this;
    }

    public DynamicQuery withWhere() {
        this.includeWhereKeyword = true;
        return this;
    }

    public QueryResult build() {
        var state = new BuildState();
        var query = processClauses(state, this.operator, true, false, this.clauses);
        if (this.includeWhereKeyword && !query.isBlank()) {
            query = " where " + query;
        }
        return state.result(query);
    }

    private String processClauses(BuildState state, QueryOperator join, boolean wrap, boolean preferPositional,
            String... expressions) {
        var validExpressions = new ArrayList<String>();
        for (var clause : expressions) {
            var expression = clause.stripTrailing();
            var shorthand = FIELD_NAME.matcher(expression).matches();
            var placeholders = shorthand ? List.of(new Placeholder(0, expression.length(), expression))
                    : placeholders(expression);
            if (placeholders.isEmpty()) {
                throw new IllegalArgumentException("Clause has no parameter: " + expression);
            }
            var values = new ArrayList<Object>(placeholders.size());
            for (var placeholder : placeholders) {
                values.add(state.value(placeholder.name(), expression, preferPositional));
            }
            if (values.stream().anyMatch(value -> value == null)) {
                continue;
            }
            state.resultParameters.addAll(values);
            if (shorthand) {
                validExpressions.add(expression + " = " + parameter(expression, state));
            } else {
                var renamed = renameParams(expression, placeholders, state);
                validExpressions.add(wrap ? "(" + renamed + ")" : renamed);
            }
        }
        return String.join(join.value, validExpressions);
    }

    private String renameParams(String expression, List<Placeholder> placeholders, BuildState state) {
        var result = new StringBuilder();
        var offset = 0;
        for (var placeholder : placeholders) {
            result.append(expression, offset, placeholder.start());
            result.append(placeholder.name() == null ? expression.substring(placeholder.start(), placeholder.end())
                    : parameter(placeholder.name(), state));
            offset = placeholder.end();
        }
        return result.append(expression, offset, expression.length()).toString();
    }

    private String parameter(String name, BuildState state) {
        return switch (this.paramNamer) {
            case NAMED -> ":" + name;
            case NUMBERED -> "?" + state.nextNumber++;
            case UNNUMBERED -> "?";
        };
    }

    /**
     * Finds parameters outside quoted SQL, comments, PostgreSQL casts and dollar-quoted strings.
     */
    private static List<Placeholder> placeholders(String sql) {
        var result = new ArrayList<Placeholder>();
        for (int i = 0; i < sql.length();) {
            char c = sql.charAt(i);
            if (c == '\'' || c == '"' || c == '`') {
                boolean escapeString = c == '\'' && i > 0 && (sql.charAt(i - 1) == 'E' || sql.charAt(i - 1) == 'e')
                        && (i == 1 || !isNameCharacter(sql.charAt(i - 2)));
                i = skipQuoted(sql, i, c, escapeString);
            } else if (c == '-' && i + 1 < sql.length() && sql.charAt(i + 1) == '-') {
                int end = sql.indexOf('\n', i + 2);
                i = end < 0 ? sql.length() : end + 1;
            } else if (c == '/' && i + 1 < sql.length() && sql.charAt(i + 1) == '*') {
                i = skipComment(sql, i);
            } else if (c == '$' && dollarQuoteEnd(sql, i) > i) {
                i = dollarQuoteEnd(sql, i);
            } else if (c == ':' && i + 1 < sql.length() && sql.charAt(i + 1) == ':') {
                i += 2;
            } else if (c == ':' && i + 1 < sql.length() && isNameCharacter(sql.charAt(i + 1))) {
                int end = i + 2;
                while (end < sql.length() && isNameCharacter(sql.charAt(end))) {
                    end++;
                }
                result.add(new Placeholder(i, end, sql.substring(i + 1, end)));
                i = end;
            } else if (c == '?') {
                result.add(new Placeholder(i, i + 1, null));
                i++;
            } else {
                i++;
            }
        }
        return result;
    }

    private static boolean isNameCharacter(char c) {
        return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || c == '_';
    }

    private static int skipQuoted(String sql, int start, char quote, boolean escapeString) {
        for (int i = start + 1; i < sql.length(); i++) {
            if (escapeString && sql.charAt(i) == '\\') {
                i++;
            } else if (sql.charAt(i) == quote) {
                if (i + 1 < sql.length() && sql.charAt(i + 1) == quote) {
                    i++;
                } else {
                    return i + 1;
                }
            }
        }
        throw new IllegalArgumentException("Unterminated quoted SQL expression: " + sql);
    }

    private static int skipComment(String sql, int start) {
        int depth = 1;
        for (int i = start + 2; i + 1 < sql.length(); i++) {
            if (sql.charAt(i) == '/' && sql.charAt(i + 1) == '*') {
                depth++;
                i++;
            } else if (sql.charAt(i) == '*' && sql.charAt(i + 1) == '/') {
                if (--depth == 0) {
                    return i + 2;
                }
                i++;
            }
        }
        throw new IllegalArgumentException("Unterminated SQL comment: " + sql);
    }

    private static int dollarQuoteEnd(String sql, int start) {
        int end = sql.indexOf('$', start + 1);
        if (end < 0) {
            return start;
        }
        for (int i = start + 1; i < end; i++) {
            if (!isNameCharacter(sql.charAt(i))) {
                return start;
            }
        }
        var tag = sql.substring(start, end + 1);
        int close = sql.indexOf(tag, end + 1);
        if (close < 0) {
            throw new IllegalArgumentException("Unterminated dollar-quoted SQL expression: " + sql);
        }
        return close + tag.length();
    }

    private record Placeholder(int start, int end, String name) {
    }

    private final class BuildState {
        private final List<Object> resultParameters = new ArrayList<>();
        private int positionalIndex;
        private int nextNumber = 1;

        Object value(String name, String expression, boolean preferPositional) {
            if (!(preferPositional && this.positionalIndex < parameters.size())
                    && dtoParameters != null && name != null && dtoParameters.containsKey(name)) {
                return dtoParameters.get(name);
            }
            if (this.positionalIndex >= parameters.size()) {
                throw new IllegalArgumentException("Not enough parameters for clause: " + expression);
            }
            return parameters.get(this.positionalIndex++);
        }

        QueryResult result(String query) {
            this.resultParameters.addAll(parameters.subList(this.positionalIndex, parameters.size()));
            return new QueryResult(query, this.resultParameters);
        }
    }

    public record QueryResult(String query, List<Object> parameters) {
        public QueryResult {
            parameters = Collections.unmodifiableList(new ArrayList<>(parameters));
        }
    }

    public static class UpdateQuery extends DynamicQuery {
        protected String whereClause;

        public UpdateQuery(String[] clauses) {
            this.clauses = clauses.clone();
        }

        @Override
        public UpdateQuery params(Object... params) {
            super.params(params);
            return this;
        }

        @Override
        public UpdateQuery paramsFromDto(@DtoParam Object dto, Object... otherParams) {
            super.paramsFromDto(dto, otherParams);
            return this;
        }

        @Override
        public UpdateQuery paramsFromDto(@DtoParam Object dto, Predicate<String> nameFilter, Object... otherParams) {
            super.paramsFromDto(dto, nameFilter, otherParams);
            return this;
        }

        @Override
        public UpdateQuery paramNamer(QueryParamNamer namer) {
            this.paramNamer = namer;
            return this;
        }

        public UpdateQuery where(String where) {
            this.whereClause = where;
            return this;
        }

        @Override
        public QueryResult build() {
            if (this.parameters.isEmpty() && super.dtoParameters == null) {
                throw new IllegalArgumentException("No parameters provided");
            }
            var state = ((DynamicQuery) this).new BuildState();
            var query = super.processClauses(state, COMMA, false, false, this.clauses);
            if (query.isBlank()) {
                throw new IllegalStateException("Invalid UPDATE statement: No fields to update.");
            }
            var finalQuery = "SET " + query;
            if (this.whereClause != null) {
                var whereQuery = super.processClauses(state, AND, false, true, this.whereClause);
                if (whereQuery.isBlank()) {
                    throw new IllegalArgumentException("UPDATE WHERE clause has null parameters");
                }
                finalQuery += " WHERE " + whereQuery;
            }
            return state.result(finalQuery);
        }
    }
}
