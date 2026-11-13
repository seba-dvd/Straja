package com.straja.monitor.check;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;

import com.straja.monitor.domain.Check;
import com.straja.monitor.domain.CheckType;
import org.springframework.stereotype.Component;

/** UP when a TCP connection to host:port is established within the timeout. */
@Component
public class TcpCheckExecutor implements CheckExecutor {

    @Override
    public CheckType type() {
        return CheckType.TCP;
    }

    @Override
    public CheckOutcome execute(String host, Check check) {
        long start = System.nanoTime();
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, check.getPort()), check.getTimeoutMs());
            long latency = elapsedMs(start);
            return CheckOutcome.up(latency, "TCP connect to port " + check.getPort() + " in " + latency + " ms");
        } catch (IOException | IllegalArgumentException e) {
            return CheckOutcome.down(e);
        }
    }

    static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
