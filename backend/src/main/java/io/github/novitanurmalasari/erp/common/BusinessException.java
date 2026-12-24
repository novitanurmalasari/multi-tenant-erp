package io.github.novitanurmalasari.erp.common;

import org.springframework.http.HttpStatus;

/** A request that breaks a business rule. Turned into an RFC 9457 problem response. */
public class BusinessException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public BusinessException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static BusinessException notFound(String what, Object id) {
        return new BusinessException(HttpStatus.NOT_FOUND, what.toUpperCase() + "_NOT_FOUND",
                "%s %s was not found".formatted(what.substring(0, 1).toUpperCase() + what.substring(1).toLowerCase(), id));
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }
}
