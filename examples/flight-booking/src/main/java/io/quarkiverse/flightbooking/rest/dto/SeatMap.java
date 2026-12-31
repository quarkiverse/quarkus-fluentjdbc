package io.quarkiverse.flightbooking.rest.dto;

import io.quarkiverse.flightbooking.repository.model.AircraftEntity;

import java.util.HashSet;
import java.util.List;

/**
 * The free and taken seats of a flight.
 */
public record SeatMap(String flightInstanceId, List<String> free, List<String> taken) {

    public static SeatMap of(String flightInstanceId, AircraftEntity aircraft, List<String> taken) {
        var takenSeats = new HashSet<>(taken);
        var free = aircraft.seats().stream().filter(seat -> !takenSeats.contains(seat)).toList();
        return new SeatMap(flightInstanceId, free, taken);
    }
}
