package com.straja.intel.provider;

import com.straja.intel.domain.IntelSource;
import com.straja.intel.domain.PublicIp;

/** One outside source of IP reputation. Adding a source means adding one implementation. */
public interface IntelProvider {

    IntelSource source();

    boolean isConfigured();

    /** Relative weight in the risk score; 0 when the provider never scores. */
    int weight();

    /** Client-side limit that keeps a burst of lookups inside the provider's free quota. */
    int requestsPerMinute();

    /** @throws ProviderException when the provider cannot answer */
    Finding lookup(PublicIp ip);
}
