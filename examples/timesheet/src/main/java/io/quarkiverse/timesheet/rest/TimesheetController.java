package io.quarkiverse.timesheet.rest;

import io.quarkiverse.fluentjdbc.runtime.repository.Sort;
import io.quarkiverse.timesheet.repository.TimesheetRepository;
import io.quarkiverse.timesheet.repository.model.TimesheetEntity;
import io.quarkiverse.timesheet.rest.dto.ProjectHours;
import io.quarkiverse.timesheet.rest.dto.TimesheetPOST;
import io.quarkiverse.timesheet.rest.dto.TimesheetPUT;
import io.quarkiverse.timesheet.rest.dto.TimesheetQuery;
import io.quarkiverse.timesheet.rest.dto.TimesheetView;
import io.quarkus.logging.Log;
import io.quarkus.security.PermissionsAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.BeanParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import java.net.URI;
import java.util.List;

@Path("/timesheets")
public class TimesheetController {

    @Inject
    TimesheetRepository repository;

    @POST
    @PermissionsAllowed(value = "timesheet:isowner", params = "entry.userId")
    public RestResponse<Void> register(@Valid TimesheetPOST entry) {
        var id = this.repository.register(entry);
        Log.infof("Timesheet entry(id=%d, %s) registered", id, entry);
        return RestResponse.created(URI.create("/timesheets/users/%d".formatted(entry.userId())));
    }

    @GET
    public List<TimesheetEntity> findAll() {
        return this.repository.findAll(Sort.by("work_date", false));
    }

    @GET
    @Path("/users/{userId}")
    @PermissionsAllowed(value = "timesheet:isowner", params = "query.userId")
    public List<TimesheetView> findByUser(@BeanParam @Valid TimesheetQuery query) {
        return this.repository.findByUser(query.userId(), query.start(), query.end());
    }

    @GET
    @Path("/users/{userId}/totals")
    @PermissionsAllowed(value = "timesheet:isowner", params = "query.userId")
    public List<ProjectHours> totalsByUser(@BeanParam @Valid TimesheetQuery query) {
        return this.repository.totalsByUser(query.userId(), query.start(), query.end());
    }

    @PUT
    @Path("/users/{userId}")
    @PermissionsAllowed("timesheet:isowner")
    public RestResponse<Void> updateHours(@RestPath int userId, @Valid TimesheetPUT entry) {
        var count = this.repository.updateHours(userId, entry);
        if (count > 0) {
            Log.infof("Timesheet entry(id=%d, %s) updated", userId, entry);
            return RestResponse.ok();
        }
        return RestResponse.noContent();
    }
}
