package io.quarkiverse.petstore.rest;

import io.quarkiverse.fluentjdbc.runtime.repository.Sort;
import io.quarkiverse.petstore.repository.VisitRepository;
import io.quarkiverse.petstore.repository.model.Visit;
import io.quarkiverse.petstore.rest.dto.VisitPOST;
import io.quarkus.logging.Log;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;

import java.util.List;
import java.util.Map;

@Path("/visits")
public class VisitController {

    @Inject
    VisitRepository repository;

    @POST
    public void save(@Valid VisitPOST visit) {
        var id = this.repository.addVisit(visit);

        if (id > 0) {
            Log.infof("Visit(id=%d) created", id);
        }
    }

    @GET
    public List<Visit> findAll(@RestQuery @DefaultValue("visitDate") String sortBy, @RestQuery @DefaultValue("false") Boolean ascending) {
        return this.repository.findAll(Sort.by(sortBy, ascending));
    }

    @GET
    @Path("/owners/{ownerId}")
    public Map<String, Object> findByOwnerId(@RestPath int ownerId) {
        return this.repository.findByOwnerId(ownerId);
    }
}
