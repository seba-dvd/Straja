package com.straja.monitor.check;

import com.straja.monitor.domain.Check;
import com.straja.monitor.domain.CheckType;

/** Probes one target according to a check's configuration. Implementations must never throw. */
public interface CheckExecutor {

    CheckType type();

    /**
     * @param host the asset's hostname or IP (already verified against the allowlist)
     * @param check the check configuration
     */
    CheckOutcome execute(String host, Check check);

    /** Wraps IPv6 literals in brackets so they can be used in URLs. */
    static String urlHost(String host) {
        return host.contains(":") && !host.startsWith("[") ? "[" + host + "]" : host;
    }
}
