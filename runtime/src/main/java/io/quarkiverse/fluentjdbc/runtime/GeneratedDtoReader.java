package io.quarkiverse.fluentjdbc.runtime;

/**
 * Implemented by the readers that the extension generates at build time, for every DTO class that the application passes
 * to {@code DynamicQuery.paramsFromDto(...)} with a statically known type.
 */
public interface GeneratedDtoReader<T> {

    Class<T> type();

    /**
     * @return the names of the fields (of a record: the components), in the order of the values returned by
     *         {@link #values(Object)}
     */
    String[] fieldNames();

    /**
     * Reads the values of all fields of the DTO, without reflection.
     *
     * @return the values in the order of {@link #fieldNames()}
     */
    Object[] values(T dto);
}
