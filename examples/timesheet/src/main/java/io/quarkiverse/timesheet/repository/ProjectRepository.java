package io.quarkiverse.timesheet.repository;

import io.quarkiverse.fluentjdbc.runtime.repository.FluentRepository;
import io.quarkiverse.timesheet.repository.model.ProjectEntity;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class ProjectRepository extends FluentRepository<ProjectEntity, Integer> {

    public ProjectRepository() {
        super("projects", "id");
    }
}
