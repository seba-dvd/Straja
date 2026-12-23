package com.straja.intel.provider;

import java.net.http.HttpClient;
import java.util.function.Consumer;
import java.util.function.Function;

import com.straja.intel.config.IntelProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriBuilder;

/**
 * GET with timeouts and one error policy for every provider. Error messages are built from the status code or
 * the exception type only: exception texts can contain the request URL or the API key header.
 */
final class ProviderHttp {

    private static final int PAYMENT_REQUIRED = 402;
    private static final int NOT_FOUND = 404;
    private static final int TOO_MANY_REQUESTS = 429;

    private final RestClient client;

    ProviderHttp(String baseUrl, IntelProperties.Http http, Consumer<HttpHeaders> credentials) {
        // HTTP/1.1 only, and redirects are not followed (the default), so a key never travels to another host.
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(http.connectTimeout())
                .build());
        requestFactory.setReadTimeout(http.readTimeout());
        this.client = RestClient.builder().baseUrl(baseUrl).requestFactory(requestFactory)
                .defaultHeaders(credentials).defaultHeader(HttpHeaders.ACCEPT, "application/json").build();
    }

    /** @return the parsed body, or null when the provider does not know the address (404) */
    <T> T get(Class<T> type, Function<UriBuilder, java.net.URI> uri) {
        T body;
        try {
            body = client.get().uri(uri).retrieve().body(type);
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            throw switch (status) {
                case NOT_FOUND -> new NotFound();
                case 401, 403 -> new ProviderException("The API key was rejected (HTTP " + status + ").", false);
                case PAYMENT_REQUIRED, TOO_MANY_REQUESTS ->
                        new ProviderException("The provider's request limit is used up.", false);
                default -> new ProviderException("The provider answered with HTTP " + status + ".",
                        e.getStatusCode().is5xxServerError());
            };
        } catch (RestClientException e) {
            throw new ProviderException("The provider could not be reached or sent an unreadable answer ("
                    + e.getMostSpecificCause().getClass().getSimpleName() + ").", true);
        } catch (IllegalArgumentException e) {
            throw new ProviderException("The API key contains characters that are not allowed.", false);
        }
        if (body == null) {
            throw new ProviderException("The provider sent an empty answer.", true);
        }
        return body;
    }

    /** Not a failure: it must not be retried and must not open the circuit breaker. */
    static final class NotFound extends RuntimeException {
        NotFound() {
            super(null, null, false, false);
        }
    }
}
