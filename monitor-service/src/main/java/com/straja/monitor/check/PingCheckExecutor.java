package com.straja.monitor.check;

import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.straja.monitor.domain.Check;
import com.straja.monitor.domain.CheckType;
import org.springframework.stereotype.Component;

/**
 * UP when the device answers one ICMP echo request (ADR 0009).
 *
 * <p>Runs the system's {@code ping}, because {@link InetAddress#isReachable} needs root for ICMP and otherwise falls
 * back to a TCP probe that takes "connection refused" for a sign of life. Behind Docker Desktop an address where
 * nobody is home is refused too, so that fallback would report switched-off devices as online.
 */
@Component
public class PingCheckExecutor implements CheckExecutor {

    /** Only a real echo reply prints a TTL; "destination host unreachable" does not, although Windows then exits with 0. */
    private static final Pattern REPLY = Pattern.compile("\\bttl[=:]\\d+", Pattern.CASE_INSENSITIVE);
    private static final Pattern TIME = Pattern.compile("[=<]\\s?(\\d+(?:[.,]\\d+)?)\\s?ms", Pattern.CASE_INSENSITIVE);
    private static final long GRACE_MS = 2_000;

    private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");

    @Override
    public CheckType type() {
        return CheckType.PING;
    }

    @Override
    public CheckOutcome execute(String host, Check check) {
        Process process = null;
        try {
            // The resolved address is passed on, never the host text, so it cannot be read as an option of ping.
            String address = InetAddress.getByName(host).getHostAddress();
            process = new ProcessBuilder(command(WINDOWS, address, check.getTimeoutMs())).redirectErrorStream(true).start();
            process.getOutputStream().close();
            if (!process.waitFor(check.getTimeoutMs() + GRACE_MS, TimeUnit.MILLISECONDS)) {
                return CheckOutcome.down(null, "No answer to ping");
            }
            return evaluate(new String(process.getInputStream().readAllBytes(), StandardCharsets.ISO_8859_1));
        } catch (IOException e) {
            return CheckOutcome.down(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return CheckOutcome.down(null, "Ping was interrupted");
        } finally {
            if (process != null) {
                process.destroyForcibly();
            }
        }
    }

    static List<String> command(boolean windows, String address, int timeoutMs) {
        return windows
                ? List.of("ping", "-n", "1", "-w", String.valueOf(timeoutMs), address)
                : List.of("ping", "-c", "1", "-W", String.valueOf(Math.ceilDiv(timeoutMs, 1000)), address);
    }

    static CheckOutcome evaluate(String output) {
        if (!REPLY.matcher(output).find()) {
            return CheckOutcome.down(null, "No answer to ping");
        }
        Matcher time = TIME.matcher(output);
        long latency = time.find() ? Math.round(Double.parseDouble(time.group(1).replace(',', '.'))) : 0;
        return CheckOutcome.up(latency, "Answered ping in " + latency + " ms");
    }
}
