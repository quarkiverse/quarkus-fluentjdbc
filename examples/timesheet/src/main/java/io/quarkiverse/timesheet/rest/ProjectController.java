package io.quarkiverse.timesheet.rest;

import io.quarkiverse.fluentjdbc.runtime.repository.Sort;
import io.quarkiverse.timesheet.repository.ProjectRepository;
import io.quarkiverse.timesheet.repository.model.ProjectEntity;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.Path;
import org.jboss.resteasy.reactive.RestPath;

import java.util.List;

@Path("/projects")
public class ProjectController {

    @Inject
    ProjectRepository repository;

    @GET
    public List<ProjectEntity> findAll() {
        return this.repository.findAll(Sort.by("code"));
    }

    @GET
    @Path("/{id}")
    public ProjectEntity findById(@RestPath int id) {
        return this.repository.findById(id).orElseThrow(NotFoundException::new);
    }
}
