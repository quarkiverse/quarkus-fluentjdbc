package io.quarkiverse.fluentjdbc.runtime.repository;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A page of rows, without the count of all rows.
 *
 * @param items the rows of the page
 * @param hasNext whether more rows follow
 * @param nextKey for keyset paging: the values of the key properties of the last row, to be given as the {@code after} of the
 *        next call, or {@code null} when there is no next page or the paging is offset based
 * @param hasPrevious for keyset paging: whether rows precede the page, always {@code false} for offset based paging
 * @param previousKey for keyset paging: the values of the key properties of the first row, to be given as the {@code before}
 *        of {@link FluentRepository#findAllKeysetBefore}, or {@code null} when there is no previous page
 */
public record Slice<T>(
        List<T> items,
        boolean hasNext,
        Map<String, Object> nextKey,
        boolean hasPrevious,
        Map<String, Object> previousKey) {

    public Slice {
        items = List.copyOf(items);
        nextKey = nextKey == null ? null : Collections.unmodifiableMap(new LinkedHashMap<>(nextKey));
        previousKey = previousKey == null ? null : Collections.unmodifiableMap(new LinkedHashMap<>(previousKey));
    }

    public Slice(List<T> items, boolean hasNext, Map<String, Object> nextKey) {
        this(items, hasNext, nextKey, false, null);
    }
}
