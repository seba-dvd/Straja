package com.straja.common.error;

/** The request is well-formed but violates a business or security rule. Mapped to HTTP 422. */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
