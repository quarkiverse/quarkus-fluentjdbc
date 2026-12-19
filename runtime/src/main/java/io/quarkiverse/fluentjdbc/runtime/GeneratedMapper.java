package io.quarkiverse.fluentjdbc.runtime;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;

import org.codejargon.fluentjdbc.api.mapper.ObjectMapperRsExtractor;

/**
 * Implemented by the mappers that the extension generates at build time, for every class that the application passes as
 * a class literal to {@code ObjectMappers.forClass(Class)}.
 */
public interface GeneratedMapper<T> {

    Class<T> type();

    /**
     * @return the names of the fields (of a record: the components), in the order of the column indexes that are passed to
     *         {@link #create}
     */
    String[] fieldNames();

    /**
     * Reads field values without constructing an instance, using the same extractors as {@link #create}.
     */
    @SuppressWarnings("rawtypes")
    Object[] readFields(ResultSet rs, int[] columns, Map<Class, ObjectMapperRsExtractor> extractors) throws SQLException;

    /**
     * Creates an instance and fills it with the values of the given columns.
     *
     * @param columns the 1-based column index in the result set for each field, in the order of {@link #fieldNames()};
     *        0 if the result set has no matching column
     */
    @SuppressWarnings("rawtypes")
    T create(ResultSet rs, int[] columns, Map<Class, ObjectMapperRsExtractor> extractors) throws SQLException;
}
