package io.quarkiverse.timesheet.rest;

import io.quarkiverse.fluentjdbc.runtime.repository.Sort;
import io.quarkiverse.timesheet.repository.UserRepository;
import io.quarkiverse.timesheet.repository.model.UserEntity;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.Path;
import org.jboss.resteasy.reactive.RestPath;

import java.util.List;

@Path("/users")
public class UserController {

    @Inject
    UserRepository repository;

    @GET
    public List<UserEntity> findAll() {
        return this.repository.findAll(Sort.by("last_name")); // lastName also works
    }

    @GET
    @Path("/{id}")
    public UserEntity findById(@RestPath int id) {
        return this.repository.findById(id).orElseThrow(NotFoundException::new);
    }
}
