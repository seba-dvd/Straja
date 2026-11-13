package com.straja.monitor.signal;

import java.net.http.HttpClient;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProviderBuilder;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.endpoint.RestClientClientCredentialsTokenResponseClient;
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.client.OAuth2ClientHttpRequestInterceptor;
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter;
import org.springframework.web.client.RestClient;

/**
 * Machine-to-machine client for incident-service: Keycloak client credentials, no shared static secrets.
 * Tokens are cached per registration and refreshed shortly before they expire.
 */
@Configuration(proxyBeanMethods = false)
public class SignalClientConfig {

    @Bean
    OAuth2AuthorizedClientManager signalAuthorizedClientManager(ClientRegistrationRepository registrations,
                                                               OAuth2AuthorizedClientService authorizedClients,
                                                               SignalProperties properties) {
        return authorizedClientManager(registrations, authorizedClients, properties);
    }

    @Bean
    IncidentSignalClient incidentSignalClient(OAuth2AuthorizedClientManager signalAuthorizedClientManager,
                                              SignalProperties properties) {
        return signalClient(signalAuthorizedClientManager, properties);
    }

    static OAuth2AuthorizedClientManager authorizedClientManager(ClientRegistrationRepository registrations,
                                                                 OAuth2AuthorizedClientService authorizedClients,
                                                                 SignalProperties properties) {
        RestClientClientCredentialsTokenResponseClient tokenClient = new RestClientClientCredentialsTokenResponseClient();
        tokenClient.setRestClient(RestClient.builder()
                .requestFactory(requestFactory(properties))
                .messageConverters(converters -> {
                    converters.clear();
                    converters.add(new FormHttpMessageConverter());
                    converters.add(new OAuth2AccessTokenResponseHttpMessageConverter());
                })
                .defaultStatusHandler(new OAuth2ErrorResponseErrorHandler())
                .build());
        AuthorizedClientServiceOAuth2AuthorizedClientManager manager =
                new AuthorizedClientServiceOAuth2AuthorizedClientManager(registrations, authorizedClients);
        manager.setAuthorizedClientProvider(OAuth2AuthorizedClientProviderBuilder.builder()
                .clientCredentials(clientCredentials -> clientCredentials.accessTokenResponseClient(tokenClient))
                .build());
        return manager;
    }

    static IncidentSignalClient signalClient(OAuth2AuthorizedClientManager manager, SignalProperties properties) {
        OAuth2ClientHttpRequestInterceptor oauth2 = new OAuth2ClientHttpRequestInterceptor(manager);
        oauth2.setClientRegistrationIdResolver(request -> SignalProperties.CLIENT_REGISTRATION_ID);
        RestClient client = RestClient.builder()
                .baseUrl(properties.incidentServiceUrl())
                .requestFactory(requestFactory(properties))
                .requestInterceptor(oauth2)
                .build();
        return new HttpIncidentSignalClient(client, properties);
    }

    private static ClientHttpRequestFactory requestFactory(SignalProperties properties) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(properties.connectTimeout())
                .build());
        factory.setReadTimeout(properties.readTimeout());
        return factory;
    }
}
