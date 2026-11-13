package com.straja.monitor.check;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import com.straja.monitor.config.MonitorProperties;
import com.straja.monitor.domain.Check;
import com.straja.monitor.domain.CheckSpec;
import com.straja.monitor.domain.CheckStatus;
import com.straja.monitor.domain.CheckType;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Probes run against servers on the loopback interface only; nothing leaves the machine. */
class CheckExecutorsTest {

    private static final String LOOPBACK = "127.0.0.1";
    private static final MonitorProperties PROPERTIES = new MonitorProperties(List.of(LOOPBACK), 0.5, 14,
            Duration.ofDays(30), new MonitorProperties.Scheduler(false, Duration.ofSeconds(1), 10, "0 15 3 * * *"));

    private HttpServer server;
    private int port;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/ok", exchange -> {
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.createContext("/redirect", exchange -> {
            exchange.getResponseHeaders().add("Location", "http://192.0.2.1/elsewhere");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        server.createContext("/error", exchange -> {
            exchange.sendResponseHeaders(503, -1);
            exchange.close();
        });
        server.createContext("/slow", exchange -> {
            try {
                Thread.sleep(400);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        port = server.getAddress().getPort();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void httpOkIsUp() {
        CheckOutcome outcome = new HttpCheckExecutor(PROPERTIES).execute(LOOPBACK, http("/ok", 2000));

        assertThat(outcome.status()).isEqualTo(CheckStatus.UP);
        assertThat(outcome.latencyMs()).isNotNull();
        assertThat(outcome.message()).startsWith("HTTP 200");
    }

    @Test
    void httpRedirectIsUpAndNotFollowed() {
        CheckOutcome outcome = new HttpCheckExecutor(PROPERTIES).execute(LOOPBACK, http("/redirect", 2000));

        assertThat(outcome.status()).isEqualTo(CheckStatus.UP);
        assertThat(outcome.message()).startsWith("HTTP 302");
    }

    @Test
    void httpServerErrorIsDown() {
        CheckOutcome outcome = new HttpCheckExecutor(PROPERTIES).execute(LOOPBACK, http("/error", 2000));

        assertThat(outcome.status()).isEqualTo(CheckStatus.DOWN);
        assertThat(outcome.message()).isEqualTo("HTTP 503");
    }

    @Test
    void slowHttpResponseIsDegraded() {
        CheckOutcome outcome = new HttpCheckExecutor(PROPERTIES).execute(LOOPBACK, http("/slow", 700));

        assertThat(outcome.status()).isEqualTo(CheckStatus.DEGRADED);
    }

    @Test
    void httpTimeoutIsDown() {
        CheckOutcome outcome = new HttpCheckExecutor(PROPERTIES).execute(LOOPBACK, http("/slow", 150));

        assertThat(outcome.status()).isEqualTo(CheckStatus.DOWN);
    }

    @Test
    void tcpOpenPortIsUpAndClosedPortIsDown() throws IOException {
        TcpCheckExecutor tcp = new TcpCheckExecutor();
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            closedPort = socket.getLocalPort();
        }

        assertThat(tcp.execute(LOOPBACK, check(CheckType.TCP, port, null, 1000)).status()).isEqualTo(CheckStatus.UP);
        CheckOutcome down = tcp.execute(LOOPBACK, check(CheckType.TCP, closedPort, null, 1000));
        assertThat(down.status()).isEqualTo(CheckStatus.DOWN);
        assertThat(down.message()).isNotBlank();
    }

    @Test
    void tlsHandshakeAgainstPlainHttpPortIsDown() {
        TlsExpiryCheckExecutor tls = new TlsExpiryCheckExecutor(PROPERTIES, Clock.systemUTC());

        assertThat(tls.execute(LOOPBACK, check(CheckType.TLS_EXPIRY, port, null, 1000)).status())
                .isEqualTo(CheckStatus.DOWN);
    }

    private Check http(String path, int timeoutMs) {
        return check(CheckType.HTTP, port, path, timeoutMs);
    }

    private static Check check(CheckType type, int port, String path, int timeoutMs) {
        return new Check(1L, new CheckSpec(type, port, path, type == CheckType.TLS_EXPIRY, 30, timeoutMs, 3, true),
                Instant.now());
    }
}
