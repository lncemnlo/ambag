package dev.lncemnlo.ambag.web;

import org.springframework.http.HttpStatus;

/** An error the user can act on; becomes RFC 7807 problem details (FR-07). */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String title;

    public ApiException(HttpStatus status, String title, String detail) {
        super(detail);
        this.status = status;
        this.title = title;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getTitle() {
        return title;
    }
}
