package io.quarkiverse.petstore.rest;

import io.quarkiverse.petstore.repository.VetRepository;
import io.quarkiverse.petstore.rest.dto.VetWithSpeciality;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;

import java.util.List;

@Path("/vets")
public class VetController {

    @Inject
    VetRepository repository;

    @GET
    public List<VetWithSpeciality> findAll() {
        return this.repository.withSpecialties();
    }
}
