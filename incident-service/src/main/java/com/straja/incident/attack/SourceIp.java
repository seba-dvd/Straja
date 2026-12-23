package com.straja.incident.attack;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.regex.Pattern;

import com.straja.common.error.BusinessRuleException;

/** Brings an address literal into one spelling, so that one attacker is never counted as two. Never uses DNS. */
final class SourceIp {

    private static final String OCTET = "(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)";
    private static final Pattern LITERAL = Pattern.compile(
            OCTET + "(\\." + OCTET + "){3}|(?=.*:)[0-9a-fA-F:.]{2,45}");

    private SourceIp() {
    }

    static String normalize(String text) {
        String trimmed = text == null ? "" : text.trim();
        if (!LITERAL.matcher(trimmed).matches()) {
            throw new BusinessRuleException("srcIp must be an IPv4 or IPv6 address");
        }
        try {
            return InetAddress.getByName(trimmed).getHostAddress();
        } catch (UnknownHostException e) {
            throw new BusinessRuleException("srcIp must be an IPv4 or IPv6 address");
        }
    }
}
