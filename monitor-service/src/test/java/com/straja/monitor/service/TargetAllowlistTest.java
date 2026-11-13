package com.straja.monitor.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import com.straja.monitor.config.MonitorProperties;
import org.junit.jupiter.api.Test;

class TargetAllowlistTest {

    private final TargetAllowlist allowlist = new TargetAllowlist(new MonitorProperties(
            List.of("demo-nginx", " Router.Home ", "10.20.0.0/16", "2001:db8::/32", "")));

    @Test
    void allowsListedHostnamesCaseInsensitively() {
        assertThat(allowlist.isAllowed("demo-nginx")).isTrue();
        assertThat(allowlist.isAllowed("ROUTER.home")).isTrue();
    }

    @Test
    void allowsIpLiteralsInsideCidrs() {
        assertThat(allowlist.isAllowed("10.20.3.4")).isTrue();
        assertThat(allowlist.isAllowed("2001:db8::1")).isTrue();
    }

    @Test
    void rejectsEverythingElse() {
        assertThat(allowlist.isAllowed("10.21.0.1")).isFalse();
        assertThat(allowlist.isAllowed("8.8.8.8")).isFalse();
        assertThat(allowlist.isAllowed("2001:db9::1")).isFalse();
        assertThat(allowlist.isAllowed("demo-nginx.evil")).isFalse();
        assertThat(allowlist.isAllowed("")).isFalse();
        assertThat(allowlist.isAllowed(null)).isFalse();
    }

    @Test
    void emptyAllowlistAllowsNothing() {
        TargetAllowlist empty = new TargetAllowlist(new MonitorProperties(List.of()));

        assertThat(empty.isAllowed("127.0.0.1")).isFalse();
    }

    @Test
    void rejectsInvalidCidrConfiguration() {
        assertThatThrownBy(() -> new TargetAllowlist(new MonitorProperties(List.of("example.com/24"))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TargetAllowlist(new MonitorProperties(List.of("10.0.0.0/33"))))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
