package com.straja.intel.domain;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;
import java.util.regex.Pattern;

import com.straja.common.error.BusinessRuleException;

/**
 * An address that may be sent to an outside provider: a literal (never resolved through DNS) in public
 * address space. Private addresses would reveal the home network, and no provider knows them anyway.
 */
public record PublicIp(String value) {

    private static final String OCTET = "(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)";
    private static final Pattern IPV4 = Pattern.compile(OCTET + "(\\." + OCTET + "){3}");
    /** Only shapes that InetAddress treats as a literal; a zone id (%eth0) is refused. */
    private static final Pattern IPV6 = Pattern.compile("(?=.*:)[0-9a-fA-F:.]{2,45}");

    /** Special-purpose ranges (IANA registries) that InetAddress has no method for. */
    private static final List<Range> RESERVED = List.of(
            range("0.0.0.0", 8), range("100.64.0.0", 10), range("192.0.0.0", 24), range("192.0.2.0", 24),
            range("198.18.0.0", 15), range("198.51.100.0", 24), range("203.0.113.0", 24), range("240.0.0.0", 4));
    private static final Range IPV6_GLOBAL_UNICAST = range("2000::", 3);
    private static final Range IPV6_DOCUMENTATION = range("2001:db8::", 32);

    public static PublicIp parse(String text) {
        String trimmed = text == null ? "" : text.trim();
        if (!IPV4.matcher(trimmed).matches() && !IPV6.matcher(trimmed).matches()) {
            throw new BusinessRuleException("Not a valid IPv4 or IPv6 address.");
        }
        InetAddress address;
        try {
            address = InetAddress.getByName(trimmed);
        } catch (UnknownHostException e) {
            throw new BusinessRuleException("Not a valid IPv4 or IPv6 address.");
        }
        if (!isPublic(address)) {
            throw new BusinessRuleException(
                    "This is a private or reserved address. Reputation services only know public ones.");
        }
        return new PublicIp(address.getHostAddress());
    }

    private static boolean isPublic(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return false;
        }
        if (address instanceof Inet6Address) {
            return IPV6_GLOBAL_UNICAST.contains(address) && !IPV6_DOCUMENTATION.contains(address);
        }
        return RESERVED.stream().noneMatch(range -> range.contains(address));
    }

    private static Range range(String network, int prefix) {
        try {
            return new Range(InetAddress.getByName(network).getAddress(), prefix);
        } catch (UnknownHostException e) {
            throw new IllegalStateException(e);
        }
    }

    private record Range(byte[] network, int prefix) {

        boolean contains(InetAddress address) {
            byte[] candidate = address.getAddress();
            for (int bit = 0; bit < prefix; bit++) {
                int mask = 0x80 >> (bit % 8);
                if ((candidate[bit / 8] & mask) != (network[bit / 8] & mask)) {
                    return false;
                }
            }
            return true;
        }
    }
}
