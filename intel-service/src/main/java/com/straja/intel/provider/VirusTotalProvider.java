package com.straja.intel.provider;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.straja.intel.config.IntelProperties;
import com.straja.intel.domain.IntelSource;
import com.straja.intel.domain.PublicIp;
import org.springframework.stereotype.Component;

/**
 * VirusTotal v3 {@code GET /ip_addresses/{ip}}. It reports how many security engines flag the address, not a
 * score, so each verdict is worth a fixed number of points. One engine alone is often a false positive and
 * therefore stays in the low range.
 */
@Component
public class VirusTotalProvider implements IntelProvider {

    private final IntelProperties.VirusTotal properties;
    private final ProviderHttp http;

    public VirusTotalProvider(IntelProperties properties) {
        this.properties = properties.virusTotal();
        this.http = new ProviderHttp(this.properties.baseUrl(), properties.http(),
                headers -> headers.set("x-apikey", this.properties.apiKey().strip()));
    }

    @Override
    public IntelSource source() {
        return IntelSource.VIRUSTOTAL;
    }

    @Override
    public boolean isConfigured() {
        return IntelProperties.isSet(properties.apiKey());
    }

    @Override
    public int weight() {
        return properties.weight();
    }

    @Override
    public int requestsPerMinute() {
        return properties.requestsPerMinute();
    }

    @Override
    public Finding lookup(PublicIp ip) {
        Response response;
        try {
            response = http.get(Response.class, uri -> uri.path("/ip_addresses/{ip}").build(ip.value()));
        } catch (ProviderHttp.NotFound e) {
            return Finding.unknown("VirusTotal does not know this address.");
        }
        Attributes attributes = response.data() == null ? null : response.data().attributes();
        if (attributes == null) {
            throw new ProviderException("The provider sent an answer without data.", false);
        }
        String asn = attributes.asn() == null ? null : "AS" + attributes.asn();
        Stats stats = attributes.stats();
        int engines = stats == null ? 0 : stats.harmless() + stats.malicious() + stats.suspicious() + stats.undetected();
        if (engines == 0) {
            return new Finding(false, null, attributes.country(), asn, attributes.asOwner(),
                    "No security engine has analysed this address yet.");
        }
        int score = Math.min(100, stats.malicious() * properties.pointsPerMalicious()
                + stats.suspicious() * properties.pointsPerSuspicious());
        return new Finding(true, score, attributes.country(), asn, attributes.asOwner(),
                "%d of %d security engines call it malicious, %d suspicious.".formatted(
                        stats.malicious(), engines, stats.suspicious()));
    }

    record Response(Data data) {
    }

    record Data(Attributes attributes) {
    }

    record Attributes(String country, Long asn, @JsonProperty("as_owner") String asOwner,
                      @JsonProperty("last_analysis_stats") Stats stats) {
    }

    record Stats(int harmless, int malicious, int suspicious, int undetected) {
    }
}
