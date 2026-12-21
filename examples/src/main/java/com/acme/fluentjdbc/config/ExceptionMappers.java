package com.acme.fluentjdbc.config;

import io.quarkus.logging.Log;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import org.codejargon.fluentjdbc.api.FluentJdbcSqlException;
import org.jboss.resteasy.reactive.server.ServerExceptionMapper;

import java.lang.reflect.InvocationTargetException;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static jakarta.ws.rs.core.Response.Status.INTERNAL_SERVER_ERROR;

public class ExceptionMappers {

    private static final int MAX_CAUSE_DEPTH = 3;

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
        Log.errorf(e, message);
        return response(INTERNAL_SERVER_ERROR, message);
    }


    @ServerExceptionMapper(priority = 3)
    public Response toResponse(Exception e) {
        Log.errorf(e, "Unexpected error: %s", getMessage(e));
        return response(INTERNAL_SERVER_ERROR, "An unexpected error occurred");
    }

    private static Response response(Response.StatusType status, String message) {
        return Response.status(status).entity(Map.of("message", message)).build();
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

