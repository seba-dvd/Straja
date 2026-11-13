package com.straja.monitor.check;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.security.GeneralSecurityException;
import java.security.cert.X509Certificate;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

import com.straja.monitor.config.MonitorProperties;
import com.straja.monitor.domain.Check;
import com.straja.monitor.domain.CheckType;
import org.springframework.stereotype.Component;

/**
 * Performs a TLS handshake and reads the server certificate's expiry.
 * UP while the certificate is valid for longer than the warning window, DEGRADED when it expires within it,
 * DOWN when it is expired or the handshake fails.
 *
 * <p>The handshake uses a trust manager that only <em>captures</em> the chain: the point is to read the
 * certificate's dates, also for self-signed certificates on our own hosts. No data is sent over the connection.
 */
@Component
public class TlsExpiryCheckExecutor implements CheckExecutor {

    private final int warningDays;
    private final Clock clock;

    public TlsExpiryCheckExecutor(MonitorProperties properties, Clock clock) {
        this.warningDays = properties.tlsWarningDays();
        this.clock = clock;
    }

    @Override
    public CheckType type() {
        return CheckType.TLS_EXPIRY;
    }

    @Override
    public CheckOutcome execute(String host, Check check) {
        AtomicReference<X509Certificate[]> captured = new AtomicReference<>();
        long start = System.nanoTime();
        try {
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, new TrustManager[]{new CapturingTrustManager(captured)}, null);
            try (SSLSocket socket = (SSLSocket) context.getSocketFactory().createSocket()) {
                socket.connect(new InetSocketAddress(host, check.getPort()), check.getTimeoutMs());
                socket.setSoTimeout(check.getTimeoutMs());
                if (!isIpLiteral(host)) {
                    SSLParameters parameters = socket.getSSLParameters();
                    parameters.setServerNames(List.of(new SNIHostName(host)));
                    socket.setSSLParameters(parameters);
                }
                socket.startHandshake();
            }
        } catch (IOException | GeneralSecurityException | IllegalArgumentException e) {
            return CheckOutcome.down(e);
        }
        long latency = TcpCheckExecutor.elapsedMs(start);
        X509Certificate[] chain = captured.get();
        if (chain == null || chain.length == 0) {
            return CheckOutcome.down(latency, "Handshake completed without a server certificate");
        }
        return evaluate(chain[0], latency);
    }

    CheckOutcome evaluate(X509Certificate certificate, long latency) {
        Instant notAfter = certificate.getNotAfter().toInstant();
        long daysLeft = Duration.between(clock.instant(), notAfter).toDays();
        String subject = certificate.getSubjectX500Principal().getName();
        if (notAfter.isBefore(clock.instant())) {
            return CheckOutcome.down(latency, "Certificate expired on " + notAfter + " (" + subject + ")");
        }
        String message = "Certificate expires in " + daysLeft + " days (" + notAfter + ", " + subject + ")";
        return daysLeft < warningDays ? CheckOutcome.degraded(latency, message) : CheckOutcome.up(latency, message);
    }

    private static boolean isIpLiteral(String host) {
        return host.matches("[0-9.]+") || host.contains(":");
    }

    /** Records the peer chain instead of validating it; see the class comment. */
    private static final class CapturingTrustManager implements X509TrustManager {

        private final AtomicReference<X509Certificate[]> captured;

        CapturingTrustManager(AtomicReference<X509Certificate[]> captured) {
            this.captured = captured;
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType) {
            // never used: this is a client-side socket
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType) {
            captured.set(chain);
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return new X509Certificate[0];
        }
    }
}
