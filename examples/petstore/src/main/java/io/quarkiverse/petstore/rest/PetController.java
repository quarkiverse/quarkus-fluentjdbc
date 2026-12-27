package io.quarkiverse.petstore.rest;

import io.quarkiverse.petstore.repository.PetRepository;
import io.quarkiverse.petstore.repository.model.Pet;
import io.quarkiverse.petstore.rest.dto.PetPUT;
import io.quarkiverse.petstore.rest.dto.PetWithVisits;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import java.util.List;

@Path("/pets")
public class PetController {

    @Inject
    PetRepository repository;

    @GET
    public List<PetWithVisits> findAll() {
        return this.repository.withVisits();
    }

    @GET
    @Path("/{id}")
    public Pet findById(@RestPath int id) {
        return this.repository.findById(id).orElseThrow(NotFoundException::new);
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
}
