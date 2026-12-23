package com.straja.intel.provider;

import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.straja.intel.config.IntelProperties;
import com.straja.intel.domain.IntelSource;
import com.straja.intel.domain.PublicIp;
import org.springframework.stereotype.Component;

/** MaxMind GeoLite City web service: where the address is and which network it belongs to. Never a score. */
@Component
public class GeoLiteProvider implements IntelProvider {

    private final IntelProperties.GeoLite properties;
    private final ProviderHttp http;

    public GeoLiteProvider(IntelProperties properties) {
        this.properties = properties.geoLite();
        this.http = new ProviderHttp(this.properties.baseUrl(), properties.http(), headers ->
                headers.setBasicAuth(this.properties.accountId().strip(), this.properties.licenseKey().strip()));
    }

    @Override
    public IntelSource source() {
        return IntelSource.GEOLITE;
    }

    @Override
    public boolean isConfigured() {
        return IntelProperties.isSet(properties.accountId()) && IntelProperties.isSet(properties.licenseKey());
    }

    @Override
    public int weight() {
        return 0;
    }

    @Override
    public int requestsPerMinute() {
        return properties.requestsPerMinute();
    }

    @Override
    public Finding lookup(PublicIp ip) {
        Response response;
        try {
            response = http.get(Response.class, uri -> uri.path("/city/{ip}").build(ip.value()));
        } catch (ProviderHttp.NotFound e) {
            return Finding.unknown("GeoLite does not know this address.");
        }
        String place = Stream.of(name(response.city()), name(response.country()))
                .filter(Objects::nonNull).collect(Collectors.joining(", "));
        Traits traits = response.traits();
        return new Finding(true, null,
                response.country() == null ? null : response.country().isoCode(),
                traits == null || traits.asn() == null ? null : "AS" + traits.asn(),
                traits == null ? null : traits.organization(),
                place.isEmpty() ? "The location is not known." : "Located in or near " + place + ".");
    }

    private static String name(Place place) {
        return place == null || place.names() == null ? null : place.names().get("en");
    }

    record Response(Place city, Place country, Traits traits) {
    }

    record Place(@JsonProperty("iso_code") String isoCode, Map<String, String> names) {
    }

    record Traits(@JsonProperty("autonomous_system_number") Long asn,
                  @JsonProperty("autonomous_system_organization") String organization) {
    }
}
