package io.quarkiverse.flightbooking.repository.model;

/**
 * An airport, keyed by its IATA code, e.g. {@code AMS}.
 */
public record AirportEntity(String code, String name, String city, String country, String timezone) {
}
