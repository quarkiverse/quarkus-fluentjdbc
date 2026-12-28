package io.quarkiverse.petstore.rest;

import io.quarkiverse.petstore.repository.PetRepository;
import io.quarkiverse.petstore.repository.model.Pet;
import io.quarkiverse.petstore.rest.dto.PetPUT;
import io.quarkiverse.petstore.rest.dto.PetSummary;
import io.quarkiverse.petstore.rest.dto.PetWithType;
import io.quarkiverse.petstore.rest.dto.PetWithVisits;
import io.quarkiverse.petstore.rest.dto.SearchCriteria;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.BeanParam;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;
import org.jboss.resteasy.reactive.RestResponse;

import java.util.List;
import java.util.Map;

@Path("/pets")
public class PetController {

    @Inject
    PetRepository repository;

    @GET
    public List<Pet> findAll() {
        return this.repository.findAll();
    }

    @GET
    @Path("/owners")
    public List<Map<String, Object>> findAllOwners() {
        return this.repository.withOwners();
    }

    @GET
    @Path("/visits")
    public List<PetWithVisits> findAllVisits() {
        return this.repository.withVisits();
    }

    @GET
    @Path("/{id}")
    public Pet findById(@RestPath int id) {
        return this.repository.findById(id).orElseThrow(NotFoundException::new);
    }

    @GET
    @Path("/{id}/all")
    public PetWithType findWithTypeInfo(@RestPath int id) {
        return this.repository.withType(id);
    }

    @GET
    @Path("/search")
    public List<PetSummary> search(@BeanParam @Valid SearchCriteria criteria) {
        // example of searching and projection and using calculated fields (age) in the filter
        var clauses = List.of(
                "name ilike concat('%', :name, '%')",
                "birth_date <= :birthDate"
        );

        return this.repository.search(clauses, criteria, PetSummary.class)
                .stream()
                .filter(pet -> criteria.maxAge() == null || pet.getAge() <= criteria.maxAge())
                .toList();
    }

    @PUT
    @Path("/{id}")
    public RestResponse<PetPUT> update(@RestPath int id, @Valid PetPUT pet) {
        var count = this.repository.updateAll(id, pet);

        if (count == 0) {
            return RestResponse.noContent();
        }
        return RestResponse.ok(pet);
    }

    @GET
    @Path("/reports")
    public List<Map<String, Object>> reports(@RestQuery @DefaultValue("false") Boolean includeZeroVisits) {
        return this.repository.reports(includeZeroVisits);
    }
}
