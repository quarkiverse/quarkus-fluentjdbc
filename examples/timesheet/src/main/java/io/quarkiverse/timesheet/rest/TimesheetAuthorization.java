package io.quarkiverse.timesheet.rest;

import io.quarkiverse.timesheet.repository.UserRepository;
import io.quarkus.logging.Log;
import io.quarkus.security.PermissionChecker;
import io.quarkus.security.identity.SecurityIdentity;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.NotFoundException;

@ApplicationScoped
public class TimesheetAuthorization {

    @Inject
    SecurityIdentity identity;

    @Inject
    UserRepository repository;

    @PermissionChecker("timesheet:isowner")
    public boolean isOwner(int userId) {
        return isAllowed(userId);
    }

    private boolean isAllowed(int userId) {
        Log.debugf("Checking permissions for userId: %d", userId);
        if (this.identity.hasRole("admin")) {
            Log.debugf("User has admin role, access granted for userId: %d", userId);
            return true;
        }

        var username = this.repository.findById(userId).orElseThrow(NotFoundException::new).firstName();
        return this.identity.getPrincipal().getName().equalsIgnoreCase(username);
    }
}
