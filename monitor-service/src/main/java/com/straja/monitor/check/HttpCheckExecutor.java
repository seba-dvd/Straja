package com.straja.monitor.check;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import com.straja.monitor.config.MonitorProperties;
import com.straja.monitor.domain.Check;
import com.straja.monitor.domain.CheckLimits;
import com.straja.monitor.domain.CheckType;
import org.springframework.stereotype.Component;

/**
 * GET {scheme}://host:port{path}. 2xx/3xx is UP, anything else or an error is DOWN,
 * a slow success is DEGRADED. Redirects are never followed (a redirect to a foreign host must
 * not turn into a probe of a host that is not on the allowlist).
 */
@Component
public class HttpCheckExecutor implements CheckExecutor {

    static final String USER_AGENT = "Straja-Monitor/0.1";

    private final HttpClient client;
    private final double degradedLatencyRatio;

    public HttpCheckExecutor(MonitorProperties properties) {
        this.client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofMillis(CheckLimits.MAX_TIMEOUT_MS))
                .build();
        this.degradedLatencyRatio = properties.degradedLatencyRatio();
    }

    @Override
    public CheckType type() {
        return CheckType.HTTP;
    }

    @Override
    public CheckOutcome execute(String host, Check check) {
        URI uri = URI.create((check.isTls() ? "https" : "http") + "://" + CheckExecutor.urlHost(host) + ":"
                + check.getPort() + check.getPath());
        HttpRequest request = HttpRequest.newBuilder(uri)
                .GET()
                .timeout(Duration.ofMillis(check.getTimeoutMs()))
                .header("User-Agent", USER_AGENT)
                .build();
        long start = System.nanoTime();
        try {
            HttpResponse<Void> response = client.send(request, HttpResponse.BodyHandlers.discarding());
            long latency = TcpCheckExecutor.elapsedMs(start);
            int code = response.statusCode();
            if (code >= 200 && code < 400) {
                String message = "HTTP " + code + " in " + latency + " ms";
                return latency >= check.getTimeoutMs() * degradedLatencyRatio
                        ? CheckOutcome.degraded(latency, message + " (slow)")
                        : CheckOutcome.up(latency, message);
            }
            return CheckOutcome.down(latency, "HTTP " + code);
        } catch (IOException | IllegalArgumentException | SecurityException e) {
            return CheckOutcome.down(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return CheckOutcome.down(e);
        }
    }
}
