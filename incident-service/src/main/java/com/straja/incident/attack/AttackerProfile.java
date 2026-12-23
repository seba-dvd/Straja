package com.straja.incident.attack;

/** What intel-service knows about an attacking address. Everything but the address may be missing. */
public record AttackerProfile(String ip, String countryCode, String asn, String networkOwner, Integer riskScore) {

    boolean isEmpty() {
        return countryCode == null && riskScore == null;
    }
}
