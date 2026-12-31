package io.quarkiverse.timesheet.repository;

import io.quarkiverse.fluentjdbc.runtime.repository.FluentRepository;
import io.quarkiverse.timesheet.repository.model.UserEntity;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class UserRepository extends FluentRepository<UserEntity, Integer> {

    public UserRepository() {
        super("users", "id");
    }
}
