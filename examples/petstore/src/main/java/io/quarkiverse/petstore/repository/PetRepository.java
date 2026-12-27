package io.quarkiverse.petstore.repository;

import io.quarkiverse.fluentjdbc.runtime.DynamicQuery;
import io.quarkiverse.fluentjdbc.runtime.FluentRepository;
import io.quarkiverse.petstore.repository.model.Pet;
import io.quarkiverse.petstore.rest.dto.PetPUT;
import io.quarkiverse.petstore.rest.dto.PetWithVisits;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

import static java.util.Locale.ROOT;

@ApplicationScoped
public class PetRepository extends FluentRepository<Pet, Integer> {

    public PetRepository() {
        super("pets", "id");
    }

    /**
     * Returns a list of pets with their visits grouped as a JSON array.
     */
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
                        ORDER BY p.name
                        """)
                .listResult(PetWithVisits::fromRow);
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
            var updated = update("type_id = t.id from types t where pets.id = ? and t.name = ?", id, typeName);
            Log.infof("Type(s) updated: %d", updated.affectedRows());
            count += updated.affectedRows();
        }

        return count;
    }
}
