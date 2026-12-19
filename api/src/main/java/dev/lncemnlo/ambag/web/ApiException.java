package dev.lncemnlo.ambag.web;

import org.springframework.http.HttpStatus;

/** An error the user can act on; becomes RFC 7807 problem details (FR-07). */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String title;
    private final String field;

    public ApiException(HttpStatus status, String title, String detail) {
        this(status, title, detail, null);
    }

    private ApiException(HttpStatus status, String title, String detail, String field) {
        super(detail);
        this.status = status;
        this.title = title;
        this.field = field;
    }

    /** A 400 about one field, in the same shape as a Bean Validation error. */
    public static ApiException onField(String field, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "Check your input", message, field);
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getTitle() {
        return title;
    }

    /** The field to show the message under, or null when it isn't about one field. */
    public String getField() {
        return field;
    }
}
