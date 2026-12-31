package io.quarkiverse.fluentjdbc.runtime.repository;

import java.util.ArrayList;
import java.util.List;

/**
 * The order of a query: one or more properties of the entity, each ascending or descending. A property is the name of a
 * field of the entity class ({@code lastName}) or of its column ({@code last_name}), never SQL, and
 * {@link FluentRepository} rejects other names.
 */
public record Sort(List<Order> orders) {

    public record Order(String property, boolean ascending) {
    }

    public Sort {
        orders = List.copyOf(orders);
    }

    public static Sort unsorted() {
        return new Sort(List.of());
    }

    public static Sort by(String sortBy, boolean ascending) {
        return new Sort(List.of(new Order(sortBy, ascending)));
    }

    /**
     * @return ascending on all properties, in the given order
     */
    public static Sort by(String... properties) {
        var orders = new ArrayList<Order>();
        for (var property : properties) {
            orders.add(new Order(property, true));
        }
        return new Sort(orders);
    }

    public static Sort asc(String property) {
        return new Sort(List.of(new Order(property, true)));
    }

    public static Sort desc(String property) {
        return new Sort(List.of(new Order(property, false)));
    }

    public Sort thenAsc(String property) {
        return then(new Order(property, true));
    }

    public Sort thenDesc(String property) {
        return then(new Order(property, false));
    }

    public boolean isSorted() {
        return !orders.isEmpty();
    }

    private Sort then(Order order) {
        var all = new ArrayList<>(orders);
        all.add(order);
        return new Sort(all);
    }
}
