package io.quarkiverse.flightbooking.repository;

import io.quarkiverse.flightbooking.repository.model.AircraftEntity;
import io.quarkiverse.flightbooking.repository.model.FlightInstanceEntity;
import io.quarkiverse.flightbooking.rest.dto.DepartureView;
import io.quarkiverse.flightbooking.rest.dto.FlightQuery;
import io.quarkiverse.flightbooking.rest.dto.SeatMap;
import io.quarkiverse.fluentjdbc.runtime.repository.FluentRepository;
import jakarta.enterprise.context.ApplicationScoped;
import org.codejargon.fluentjdbc.api.mapper.Mappers;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@ApplicationScoped
public class FlightInstanceRepository extends FluentRepository<FlightInstanceEntity, String> {

    private static final String BOARD = """
            SELECT fi.id, fi.flight_number, fi.origin, fi.destination, fi.departure_at, fi.arrival_at, fi.status, fi.price_cents,
                   CAST(fi.capacity - (SELECT count(*) FROM tickets t WHERE t.flight_instance_id = fi.id) AS integer) AS seats_available
            FROM flight_instances fi
            """;

    public FlightInstanceRepository() {
        super("flight_instances", "id");
    }

    /**
     * The departures of an airport on a local date, a prefix scan on the smart key: {@code id LIKE 'AMS-20260715-%'}. No join needed.
     */
    public List<DepartureView> departures(FlightQuery query) {
        return query()
                .select(BOARD + "WHERE fi.id LIKE ? ORDER BY fi.departure_at")
                .params(query.departurePrefix() + "%")
                .listResult(mapper(DepartureView.class));
    }

    /**
     * The arrivals of an airport on a local date. The destination is not part of the key, so this uses the denormalised destination column;
     * the only lookup is the time zone of the airport to find the bounds of its local day.
     */
    public List<DepartureView> arrivals(FlightQuery query) {
        return query()
                .select(BOARD + """
                        WHERE fi.destination = :airport
                          AND fi.arrival_at >= CAST(:date AS timestamp) AT TIME ZONE (SELECT a.timezone FROM airports a WHERE a.code = :airport)
                          AND fi.arrival_at <  (CAST(:date AS timestamp) + INTERVAL '1 day') AT TIME ZONE (SELECT a.timezone FROM airports a WHERE a.code = :airport)
                        ORDER BY fi.arrival_at
                        """)
                .namedParams(Map.of("airport", query.airport(), "date", query.dateOrToday()))
                .listResult(mapper(DepartureView.class));
    }

    public Optional<DepartureView> board(String id) {
        return query()
                .select(BOARD + "WHERE fi.id = ?")
                .params(id)
                .firstResult(mapper(DepartureView.class));
    }

    public Optional<SeatMap> seatMap(String id) {
        return findById(id).map(instance -> {
            var aircraft = query()
                    .select("SELECT * FROM aircraft WHERE registration = ?")
                    .params(instance.aircraftRegistration())
                    .firstResult(mapper(AircraftEntity.class))
                    .orElseThrow();
            var taken = query()
                    .select("SELECT seat_no FROM tickets WHERE flight_instance_id = ? ORDER BY seat_no")
                    .params(id)
                    .listResult(Mappers.singleString());
            return SeatMap.of(id, aircraft, taken);
        });
    }
}
