package io.quarkiverse.petstore.repository;

import io.quarkiverse.fluentjdbc.runtime.repository.FluentRepository;
import io.quarkiverse.petstore.repository.model.Owner;
import jakarta.enterprise.context.ApplicationScoped;
import org.codejargon.fluentjdbc.api.mapper.Mappers;

import java.util.List;
import java.util.Map;

@ApplicationScoped
public class OwnerRepository extends FluentRepository<Owner, Integer> {

    public OwnerRepository() {
        super("owners", "id");
    }

    public List<Map<String, Object>> findAllWithPets() {
        return query()
                .select("""
                        SELECT o.first_name, o.last_name::text, o.address, o.city, o.telephone,
                               coalesce(
                                   json_agg(p.name) filter (where p.id is not null), 
                                   '[]'
                               )::text as pets
                        FROM owners o
                        LEFT JOIN pets p on p.owner_id = o.id
                        GROUP BY o.id, o.first_name, o.last_name, o.address, o.city, o.telephone
                        ORDER BY o.first_name
                        """)
                .listResult(Mappers.map());
    }
}
