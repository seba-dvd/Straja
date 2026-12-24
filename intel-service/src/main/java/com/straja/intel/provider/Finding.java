package com.straja.intel.provider;

/**
 * What a provider knows about an address. Everything but the detail may be null.
 *
 * @param known false when the provider answered that it has no data
 */
public record Finding(boolean known, Integer score, String countryCode, String asn, String networkOwner,
                      String detail) {

    static Finding unknown(String detail) {
        return new Finding(false, null, null, null, null, detail);
    }
}
