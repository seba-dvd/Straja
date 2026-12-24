package com.straja.monitor.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.straja.common.error.BusinessRuleException;
import com.straja.monitor.api.dto.CheckRequest;
import com.straja.monitor.domain.CheckSpec;
import com.straja.monitor.domain.CheckType;
import org.junit.jupiter.api.Test;

class CheckServiceNormalizeTest {

    @Test
    void httpDefaultsToPort80AndRootPath() {
        CheckSpec spec = CheckService.normalize(request(CheckType.HTTP, null, null, null));

        assertThat(spec.port()).isEqualTo(80);
        assertThat(spec.path()).isEqualTo("/");
        assertThat(spec.tls()).isFalse();
        assertThat(spec.enabled()).isTrue();
    }

    @Test
    void httpsDefaultsToPort443() {
        assertThat(CheckService.normalize(request(CheckType.HTTP, null, null, true)).port()).isEqualTo(443);
    }

    @Test
    void tlsExpiryDefaultsToPort443AndAlwaysUsesTls() {
        CheckSpec spec = CheckService.normalize(request(CheckType.TLS_EXPIRY, null, null, false));

        assertThat(spec.port()).isEqualTo(443);
        assertThat(spec.tls()).isTrue();
    }

    @Test
    void tcpRequiresPort() {
        assertThatThrownBy(() -> CheckService.normalize(request(CheckType.TCP, null, null, null)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void pingHasNoPort() {
        assertThat(CheckService.normalize(request(CheckType.PING, null, null, null)).port()).isNull();
        assertThatThrownBy(() -> CheckService.normalize(request(CheckType.PING, 80, null, null)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void pathOnlyForHttp() {
        assertThatThrownBy(() -> CheckService.normalize(request(CheckType.TCP, 22, "/x", null)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void timeoutMustBeShorterThanInterval() {
        CheckRequest request = new CheckRequest(CheckType.TCP, 22, null, null, 10, 10_000, 3, true);

        assertThatThrownBy(() -> CheckService.normalize(request)).isInstanceOf(BusinessRuleException.class);
    }

    private static CheckRequest request(CheckType type, Integer port, String path, Boolean tls) {
        return new CheckRequest(type, port, path, tls, 30, 2000, 3, null);
    }
}
