package com.straja.intel.provider;

import com.straja.intel.config.IntelProperties;
import com.straja.intel.domain.IntelSource;
import com.straja.intel.domain.PublicIp;
import org.springframework.stereotype.Component;

/** AbuseIPDB v2 {@code GET /check}: a 0-100 confidence score from user reports, used as it is. */
@Component
public class AbuseIpDbProvider implements IntelProvider {

    private final IntelProperties.AbuseIpDb properties;
    private final ProviderHttp http;

    public AbuseIpDbProvider(IntelProperties properties) {
        this.properties = properties.abuseIpdb();
        this.http = new ProviderHttp(this.properties.baseUrl(), properties.http(),
                headers -> headers.set("Key", this.properties.apiKey().strip()));
    }

    @Override
    public IntelSource source() {
        return IntelSource.ABUSEIPDB;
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
            response = http.get(Response.class, uri -> uri.path("/check")
                    .queryParam("ipAddress", "{ip}")
                    .queryParam("maxAgeInDays", properties.maxAgeDays())
                    .build(ip.value()));
        } catch (ProviderHttp.NotFound e) {
            return Finding.unknown("AbuseIPDB does not know this address.");
        }
        Data data = response.data();
        if (data == null || data.abuseConfidenceScore() == null) {
            throw new ProviderException("The provider sent an answer without a score.", false);
        }
        String reports = data.totalReports() == 0
                ? "No abuse reports in the last " + properties.maxAgeDays() + " days."
                : "%d abuse %s from %d %s in the last %d days.".formatted(
                        data.totalReports(), data.totalReports() == 1 ? "report" : "reports",
                        data.numDistinctUsers(), data.numDistinctUsers() == 1 ? "user" : "users",
                        properties.maxAgeDays());
        String usage = IntelProperties.isSet(data.usageType()) ? " Used as: " + data.usageType() + "." : "";
        String tor = data.isTor() ? " Tor node." : "";
        return new Finding(true, Math.clamp(data.abuseConfidenceScore(), 0, 100), data.countryCode(), null,
                data.isp(), reports + usage + tor);
    }

    record Response(Data data) {
    }

    record Data(Integer abuseConfidenceScore, String countryCode, String usageType, String isp, boolean isTor,
                int totalReports, int numDistinctUsers) {
    }
}
