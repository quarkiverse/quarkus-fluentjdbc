package io.quarkiverse.timesheet.repository;

import io.quarkiverse.fluentjdbc.runtime.repository.FluentRepository;
import io.quarkiverse.timesheet.repository.model.TimesheetEntity;
import io.quarkiverse.timesheet.rest.dto.ProjectHours;
import io.quarkiverse.timesheet.rest.dto.TimesheetPOST;
import io.quarkiverse.timesheet.rest.dto.TimesheetPUT;
import io.quarkiverse.timesheet.rest.dto.TimesheetView;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.BadRequestException;
import org.codejargon.fluentjdbc.api.mapper.Mappers;

import java.time.LocalDate;
import java.util.List;

@ApplicationScoped
public class TimesheetRepository extends FluentRepository<TimesheetEntity, Integer> {

    public TimesheetRepository() {
        super("timesheet_entries", "id");
    }

    public int register(TimesheetPOST entry) {
        return insertBuilder(entry)
                .errorHandler((err, sql) -> {
                    Log.debugf("SQL error while inserting timesheet entry: %s, code: %s", err.getMessage(), err.getSQLState());
                    switch (err.getSQLState()) {
                        case "23514" -> throw new BadRequestException("The hours of user(id=%d) on %s would exceed the maximum of 8 hours per day".formatted(entry.userId(), entry.workDate()));
                        case "23505" -> throw new BadRequestException("Timesheet entry for user(id=%d) does already exist".formatted(entry.userId()));
                    }
                    throw err;
                })
                .runFetchGenKeys(Mappers.singleInteger())
                .firstKey()
                .orElseThrow();
    }

    public List<TimesheetView> findByUser(int userId, LocalDate from, LocalDate to) {
        return query()
                .select("""
                        SELECT t.id, t.work_date, p.code AS project_code, p.name AS project_name, t.hours, t.description
                        FROM timesheet_entries t
                        JOIN projects p ON p.id = t.project_id
                        WHERE t.user_id = ? AND t.work_date BETWEEN ? AND ?
                        ORDER BY t.work_date DESC, p.code
                        """)
                .params(userId, from, to)
                .listResult(mapper(TimesheetView.class));
    }

    public List<ProjectHours> totalsByUser(int userId, LocalDate from, LocalDate to) {
        return query()
                .select("""
                        SELECT p.code AS project_code, p.name AS project_name, SUM(t.hours) AS total_hours
                        FROM timesheet_entries t
                        JOIN projects p ON p.id = t.project_id
                        WHERE t.user_id = ? AND t.work_date BETWEEN ? AND ?
                        GROUP BY p.code, p.name
                        ORDER BY p.code
                        """)
                .params(userId, from, to)
                .listResult(mapper(ProjectHours.class));
    }

    public long updateHours(int userId, TimesheetPUT entry) {
        return update(
                "hours = ? WHERE user_id = ? AND work_date = ? AND project_id = ?",
                entry.hours(), userId, entry.workDate(), entry.projectId()
        ).affectedRows();
    }
}
