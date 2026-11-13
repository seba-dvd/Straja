package com.straja.monitor.service;

import java.math.BigInteger;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import com.straja.monitor.config.MonitorProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Security control: monitor-service only checks targets we own (CLAUDE.md §5).
 * A host is allowed if its name is listed exactly, or if every address it resolves to falls inside a listed CIDR.
 * It is enforced when an asset is saved and again before every check run.
 */
@Component
public class TargetAllowlist {

    private final Set<String> hostnames;
    private final List<Cidr> cidrs;

    @Autowired
    public TargetAllowlist(MonitorProperties properties) {
        this(properties.allowedTargets());
    }

    TargetAllowlist(List<String> allowedTargets) {
        this.hostnames = allowedTargets.stream()
                .map(String::trim).filter(entry -> !entry.isEmpty() && !entry.contains("/"))
                .map(entry -> entry.toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
        this.cidrs = allowedTargets.stream()
                .map(String::trim).filter(entry -> entry.contains("/"))
                .map(Cidr::parse)
                .toList();
    }

    public boolean isAllowed(String host) {
        if (host == null || host.isBlank()) {
            return false;
        }
        if (hostnames.contains(host.trim().toLowerCase(Locale.ROOT))) {
            return true;
        }
        if (cidrs.isEmpty()) {
            return false;
        }
        try {
            InetAddress[] addresses = InetAddress.getAllByName(host.trim());
            for (InetAddress address : addresses) {
                if (cidrs.stream().noneMatch(cidr -> cidr.contains(address))) {
                    return false;
                }
            }
            return addresses.length > 0;
        } catch (UnknownHostException e) {
            return false;
        }
    }

    record Cidr(byte[] network, int prefixLength) {

        static Cidr parse(String value) {
            String[] parts = value.split("/", 2);
            try {
                byte[] address = InetAddress.getByName(parts[0]).getAddress();
                int prefix = Integer.parseInt(parts[1]);
                if (!isIpLiteral(parts[0]) || prefix < 0 || prefix > address.length * 8) {
                    throw new IllegalArgumentException("Invalid CIDR in straja.monitor.allowed-targets: " + value);
                }
                return new Cidr(address, prefix);
            } catch (UnknownHostException | NumberFormatException e) {
                throw new IllegalArgumentException("Invalid CIDR in straja.monitor.allowed-targets: " + value, e);
            }
        }

        boolean contains(InetAddress address) {
            byte[] candidate = address.getAddress();
            if (candidate.length != network.length) {
                return false;
            }
            int bits = network.length * 8;
            BigInteger mask = prefixLength == 0 ? BigInteger.ZERO
                    : BigInteger.ONE.shiftLeft(prefixLength).subtract(BigInteger.ONE).shiftLeft(bits - prefixLength);
            return new BigInteger(1, candidate).and(mask).equals(new BigInteger(1, network).and(mask));
        }

        private static boolean isIpLiteral(String value) {
            return value.matches("[0-9.]+") || value.contains(":");
        }
    }
}
