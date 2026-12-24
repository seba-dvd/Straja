package com.straja.intel.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.straja.common.error.BusinessRuleException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PublicIpTest {

    @ParameterizedTest
    @CsvSource({
            "8.8.8.8, 8.8.8.8",
            "' 1.1.1.1 ', 1.1.1.1",
            "172.32.0.1, 172.32.0.1",
            "100.128.0.1, 100.128.0.1",
            "2001:4860:4860::8888, 2001:4860:4860:0:0:0:0:8888",
            "2001:4860:4860:0:0:0:0:8888, 2001:4860:4860:0:0:0:0:8888",
            "::ffff:8.8.8.8, 8.8.8.8"})
    void acceptsPublicAddressesInOneCanonicalForm(String text, String canonical) {
        assertThat(PublicIp.parse(text).value()).isEqualTo(canonical);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "0.0.0.0", "10.0.0.1", "100.64.0.1", "127.0.0.1", "169.254.1.1", "172.16.0.1", "192.168.1.1", "192.0.2.1",
            "198.18.0.1", "198.51.100.7", "203.0.113.9", "224.0.0.1", "255.255.255.255",
            "::", "::1", "fe80::1", "fc00::1", "fd12::1", "ff02::1", "2001:db8::1", "::ffff:192.168.1.1"})
    void refusesPrivateAndReservedAddresses(String text) {
        assertThatThrownBy(() -> PublicIp.parse(text))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("private or reserved");
    }

    /** Host names and short forms would make InetAddress ask DNS or guess an address. */
    @ParameterizedTest
    @ValueSource(strings = {"", "example.com", "8.8.8", "134744072", "8.8.8.256", "08.8.8.8", "8.8.8.8/32", "fe80::1%eth0",
            ":::", "abcd", "2001:4860::8888::1"})
    void refusesAnythingThatIsNotAnAddressLiteral(String text) {
        assertThatThrownBy(() -> PublicIp.parse(text))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("Not a valid");
    }
}
