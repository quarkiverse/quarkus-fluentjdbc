package io.quarkiverse.fluentjdbc.runtime.repository;

/**
 * A page of an offset based query.
 *
 * @param index the zero based number of the page
 * @param size the maximum number of rows of a page
 */
public record Page(int index, int size) {

    public Page {
        if (index < 0) {
            throw new IllegalArgumentException("The page index must not be negative: " + index);
        }
        if (size < 1) {
            throw new IllegalArgumentException("The page size must be at least 1: " + size);
        }
    }

    public static Page of(int index, int size) {
        return new Page(index, size);
    }

    /**
     * @return the first page
     */
    public static Page ofSize(int size) {
        return new Page(0, size);
    }

    public Page next() {
        return new Page(index + 1, size);
    }

    public long offset() {
        return (long) index * size;
    }
}
