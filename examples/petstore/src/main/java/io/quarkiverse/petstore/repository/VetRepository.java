package io.quarkiverse.petstore.repository;

import io.quarkiverse.fluentjdbc.runtime.repository.FluentRepository;
import io.quarkiverse.petstore.repository.model.Vet;
import io.quarkiverse.petstore.rest.dto.VetWithSpeciality;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

@ApplicationScoped
public class VetRepository extends FluentRepository<Vet, Integer> {

    public VetRepository() {
        super("vets", "id");
    }

    /**
     * Returns a list of vets with their specialties grouped as a JSON array.
     * Useful for mapping and returning 1-to-many relations.
     * Manual mapping is used here (fromRow).
     */
    public List<VetWithSpeciality> withSpecialties() {
        return query()
                .select("""
                        SELECT v.id, v.first_name, v.last_name, coalesce(json_agg(s.name) filter (where s.name is not null), '[]') as specialties
                        FROM vets v
                        LEFT JOIN vet_specialties vs ON v.id = vs.vet_id
                        LEFT JOIN specialties s ON vs.specialty_id = s.id
                        GROUP BY v.id, v.first_name, v.last_name
                        """)
                .listResult(VetWithSpeciality::fromRow);
    }
}
