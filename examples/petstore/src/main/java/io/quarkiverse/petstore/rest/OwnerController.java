package io.quarkiverse.petstore.rest;

import io.quarkiverse.fluentjdbc.runtime.repository.Sort;
import io.quarkiverse.petstore.repository.OwnerRepository;
import io.quarkiverse.petstore.repository.model.Owner;
import io.quarkiverse.petstore.rest.dto.OwnerPUT;
import io.quarkus.logging.Log;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import java.util.List;
import java.util.Map;

@Path("/owners")
public class OwnerController {

    @Inject
    OwnerRepository repository;

    @GET
    public List<Owner> findAll() {
        return this.repository.findAll(Sort.by("firstName"));
    }

    @GET
    @Path("/pets")
    public List<Map<String, Object>> findAllWithPets() {
        return this.repository.findAllWithPets();
    }

    @GET
    @Path("/{id}")
    public Owner findById(@RestPath int id) {
        return this.repository.findById(id).orElseThrow(NotFoundException::new);
    }

    @PUT
    @Path("/{id}")
    public RestResponse<OwnerPUT> update(@RestPath int id, @Valid OwnerPUT owner) {
        var count = this.repository.updateDynamic(id, owner);

        if (count.affectedRows() > 0) {
            Log.infof("Updated owners: %s", count.affectedRows());
            return RestResponse.ok(owner);
        }
        return RestResponse.noContent();
    }
}
