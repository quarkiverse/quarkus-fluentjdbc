package io.quarkiverse.flightbooking.rest;

import io.quarkus.logging.Log;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import org.codejargon.fluentjdbc.api.FluentJdbcSqlException;
import org.jboss.resteasy.reactive.server.ServerExceptionMapper;

import java.lang.reflect.InvocationTargetException;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static jakarta.ws.rs.core.Response.Status.BAD_REQUEST;
import static jakarta.ws.rs.core.Response.Status.CONFLICT;
import static jakarta.ws.rs.core.Response.Status.INTERNAL_SERVER_ERROR;

public class ExceptionMappers {
    private static final int MAX_CAUSE_DEPTH = 3;
    private static final String UNIQUE_VIOLATION = "23505";
    private static final String FOREIGN_KEY_VIOLATION = "23503";
    private static final String CHECK_VIOLATION = "23514";

    @ServerExceptionMapper(priority = 1)
    public Response toResponse(WebApplicationException e) {
        var message = getMessage(e);
        var status = e.getResponse().getStatus();
        if (status >= 500) {
            Log.error(message, e);
        } else {
            Log.warnf("Request failed with status %d: %s", status, message);
        }
        return response(e.getResponse().getStatusInfo(), message);
    }

    @ServerExceptionMapper(priority = 1)
    public Response toResponse(FluentJdbcSqlException e) {
        var message = getMessage(e.getCause());
        var status = statusOf(e);
        if (status == INTERNAL_SERVER_ERROR) {
            Log.errorf(e, message);
        } else {
            Log.warnf("Request failed with status %d: %s", status.getStatusCode(), message);
        }
        return response(status, message);
    }

    @ServerExceptionMapper(priority = 3)
    public Response toResponse(Exception e) {
        Log.errorf(e, "Unexpected error: %s", getMessage(e));
        return response(INTERNAL_SERVER_ERROR, "An unexpected error occurred");
    }

    private static Response response(Response.StatusType status, String message) {
        return Response.status(status).entity(Map.of("message", message)).build();
    }

    private static Response.Status statusOf(Throwable e) {
        for (var cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql && sql.getSQLState() != null) {
                return switch (sql.getSQLState()) {
                    case UNIQUE_VIOLATION -> CONFLICT;
                    case FOREIGN_KEY_VIOLATION, CHECK_VIOLATION -> BAD_REQUEST;
                    default -> INTERNAL_SERVER_ERROR;
                };
            }
        }
        return INTERNAL_SERVER_ERROR;
    }

    /**
     * Returns the message of the deepest cause that has one, so the real error surfaces instead of a generic wrapper message.
     */
    private static String getMessage(Throwable e) {
        String message = null;
        for (var cause : causeChain(e)) {
            if (hasText(cause.getMessage())) {
                message = cause.getMessage();
            } else if (message != null) {
                break;
            }
        }
        return message == null ? "No error message was provided" : message.strip();
    }

    /**
     * The exception followed by its causes, at most {@link #MAX_CAUSE_DEPTH} deep.
     * {@link InvocationTargetException}s are skipped because they wrap the exception thrown by the invoked method.
     */
    private static List<Throwable> causeChain(Throwable e) {
        return Stream.iterate(e, cause -> cause != null, Throwable::getCause)
                .limit(MAX_CAUSE_DEPTH)
                .filter(cause -> !(cause instanceof InvocationTargetException))
                .toList();
    }

    private static boolean hasText(String text) {
        return text != null && !text.isBlank();
    }
}
