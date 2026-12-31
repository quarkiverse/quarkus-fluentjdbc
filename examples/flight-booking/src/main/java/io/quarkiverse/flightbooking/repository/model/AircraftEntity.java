package io.quarkiverse.flightbooking.repository.model;

import java.util.List;
import java.util.stream.IntStream;

/**
 * An aircraft, keyed by its registration, e.g. {@code PH-BXA}. The seat layout is rows 1..seatRows times the letters in seatLetters.
 */
public record AircraftEntity(String registration, String model, Integer seatRows, String seatLetters) {

    public List<String> seats() {
        return IntStream.rangeClosed(1, this.seatRows)
                .boxed()
                .flatMap(row -> this.seatLetters.chars().mapToObj(letter -> "%d%c".formatted(row, letter)))
                .toList();
    }
}
