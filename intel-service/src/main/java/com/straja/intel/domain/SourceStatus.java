package com.straja.intel.domain;

public enum SourceStatus {
    OK,
    /** The provider answered, but does not know this address. */
    NO_DATA,
    FAILED,
    NOT_CONFIGURED
}
