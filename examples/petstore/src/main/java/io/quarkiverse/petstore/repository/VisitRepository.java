package io.quarkiverse.petstore.repository;

import io.quarkiverse.fluentjdbc.runtime.repository.FluentRepository;
import io.quarkiverse.petstore.repository.model.Visit;
import io.quarkiverse.petstore.rest.dto.VisitPOST;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.NotFoundException;
import org.codejargon.fluentjdbc.api.mapper.Mappers;

import java.util.Map;

@ApplicationScoped
public class VisitRepository extends FluentRepository<Visit, Integer> {

    public VisitRepository() {
        super("visits", "id");
    }

    public long addVisit(VisitPOST visit) {
        return query()
                .update("""
                            INSERT INTO visits (id, pet_id, visit_date, description) 
                            VALUES (
                                        (select max(id) + 1 from visits), 
                                        (select id from pets where name = ?), 
                                         ?, 
                                         ?
                                    )
                        """)
                .params(visit.petName(), visit.visitDate(), visit.description())
                .errorHandler((err, sql) -> {
                    throw new NotFoundException("Pet(name=%s) not found".formatted(visit.petName()));
                })
                .runFetchGenKeys(Mappers.singleInteger())
                .firstKey()
                .orElse(-1);
    }

    public Map<String, Object> findByOwnerId(int ownerId) {
        return query()
                .select("""
                            SELECT o.first_name, o.last_name::text, p.name pet_name, t.name type_name, v.visit_date, v.description
                            FROM visits v
                            JOIN pets p on p.id = v.pet_id
                            JOIN types t on t.id = p.type_id
                            JOIN owners o on o.id = p.owner_id
                            WHERE o.id = ?
                            ORDER BY v.visit_date DESC
                        """)
                .params(ownerId)
                .firstResult(Mappers.map())
                .orElseThrow(NotFoundException::new);
    }
}
