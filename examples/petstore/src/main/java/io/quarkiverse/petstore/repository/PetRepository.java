package io.quarkiverse.petstore.repository;

import io.quarkiverse.fluentjdbc.runtime.repository.DynamicQuery;
import io.quarkiverse.fluentjdbc.runtime.repository.FluentRepository;
import io.quarkiverse.petstore.repository.model.Pet;
import io.quarkiverse.petstore.rest.dto.PetPUT;
import io.quarkiverse.petstore.rest.dto.PetWithType;
import io.quarkiverse.petstore.rest.dto.PetWithVisits;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.NotFoundException;
import org.codejargon.fluentjdbc.api.mapper.Mappers;

import java.util.List;
import java.util.Map;

import static java.util.Locale.ROOT;

@ApplicationScoped
public class PetRepository extends FluentRepository<Pet, Integer> {

    public PetRepository() {
        super("pets", "id");
    }

    /**
     * Returns a list of pets with their visits grouped as a JSON array.
     */
    // manual projection to a DTO
    public List<PetWithVisits> withVisits() {
        return query()
                .select("""
                        SELECT p.id, p.name, p.birth_date, t.name as type,
                               coalesce(
                                   json_agg(json_build_object('visit_date', v.visit_date, 'description', v.description)) filter (where v.id is not null), 
                                   '[]'
                               ) as visit_dates
                        FROM pets p
                        JOIN types t on t.id = p.type_id
                        LEFT JOIN visits v on v.pet_id = p.id
                        GROUP BY p.id, p.name, p.birth_date, t.name
                        HAVING count(v.id) > 0
                        ORDER BY p.name
                        """)
                .listResult(PetWithVisits::fromRow);
    }

    // projection to a map
    public List<Map<String, Object>> withOwners() {
        return query()
                .select("""
                        SELECT o.first_name, o.last_name::text, coalesce(json_agg(p.name), '[]')::text as pet_names
                        FROM pets p
                        JOIN owners o on o.id = p.owner_id
                        GROUP BY o.first_name, o.last_name
                        """)
                .listResult(Mappers.map());
    }

    // projection to a DTO
    public PetWithType withType(int id) {
        return query()
                .select("""
                        SELECT p.name name, t.name as type, p.birth_date
                        FROM pets p
                        JOIN types t on t.id = p.type_id
                        WHERE p.id = ?
                        """)
                .params(id)
                .firstResult(mapper(PetWithType.class))
                .orElseThrow(NotFoundException::new);
    }

    public List<Map<String, Object>> reports(Boolean includeZeroVisits) {
        var havingClause = Boolean.TRUE.equals(includeZeroVisits) ? "" : "HAVING count(v.id) > 0";
        return query()
                .select("""
                        SELECT p.name, p.birth_date, t.name as type, count(v.id) as visit_count
                        FROM pets p
                        JOIN types t on t.id = p.type_id
                        LEFT JOIN visits v on v.pet_id = p.id
                        GROUP BY p.id, p.name, p.birth_date, t.name
                        %s
                        ORDER BY p.name
                        """.formatted(havingClause))
                .listResult(Mappers.map());
    }

    public long updateAll(int id, PetPUT pet) {
        var count = 0L;

        if (pet.name() != null || pet.birthDate() != null) {
            // only update non-null fields
            var updated = updateDynamic(new DynamicQuery()
                    .updateClauses("name", "birth_date")
                    .where("id = :id")
                    .params(pet.name(), pet.birthDate(), id)
            );
            Log.infof("Pet(s) updated: %d", updated.affectedRows());
            count = updated.affectedRows();
        }

        if (pet.type() != null) {
            var typeName = pet.type().name().toLowerCase(ROOT);
            var updated = update("set type_id = t.id from types t where pets.id = ? and t.name = ?", id, typeName);

            if (updated.affectedRows() > 0) {
                Log.infof("Type(s) updated: %d", updated.affectedRows());
            }
            count += updated.affectedRows();
        }

        return count;
    }
}
