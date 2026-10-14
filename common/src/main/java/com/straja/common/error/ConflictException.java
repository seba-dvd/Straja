package com.straja.common.error;

/** The request conflicts with the current state of the resource (e.g. invalid lifecycle transition). Mapped to HTTP 409. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
