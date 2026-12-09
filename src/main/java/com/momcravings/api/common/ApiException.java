package com.momcravings.api.common;

import java.util.Map;

import org.springframework.http.HttpStatus;

/**
 * An expected failure, returned to the client as a ProblemDetail body
 * ({@code status, title, detail, errors}), the shape the frontend's ApiError model expects.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String title;
    private final Map<String, String> errors;

    public ApiException(HttpStatus status, String title, String detail, Map<String, String> errors) {
        super(detail);
        this.status = status;
        this.title = title;
        this.errors = errors;
    }

    public ApiException(HttpStatus status, String title, String detail) {
        this(status, title, detail, null);
    }

    public static ApiException notFound(String entity) {
        return new ApiException(HttpStatus.NOT_FOUND, "Not found", entity + " not found.");
    }

    public static ApiException conflict(String title, String detail, String field, String fieldMessage) {
        return new ApiException(HttpStatus.CONFLICT, title, detail, field == null ? null : Map.of(field, fieldMessage));
    }

    public static ApiException badRequest(String title, String detail) {
        return new ApiException(HttpStatus.BAD_REQUEST, title, detail);
    }

    public HttpStatus status() {
        return status;
    }

    public String title() {
        return title;
    }

    public Map<String, String> errors() {
        return errors;
    }

    /** Extra top-level members of the ProblemDetail body, e.g. {@code attemptsLeft}. */
    private final Map<String, Object> properties = new java.util.LinkedHashMap<>();

    public ApiException with(String name, Object value) {
        properties.put(name, value);
        return this;
    }

    public Map<String, Object> properties() {
        return properties;
    }
}
