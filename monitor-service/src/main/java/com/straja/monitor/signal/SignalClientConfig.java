package com.straja.monitor.signal;

import com.straja.common.client.MachineRestClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;

/** Machine-to-machine client for incident-service. */
@Configuration(proxyBeanMethods = false)
public class SignalClientConfig {

    @Bean
    IncidentSignalClient incidentSignalClient(ClientRegistrationRepository registrations,
                                              OAuth2AuthorizedClientService authorizedClients,
                                              SignalProperties properties) {
        return new HttpIncidentSignalClient(MachineRestClient.create(registrations, authorizedClients,
                SignalProperties.CLIENT_REGISTRATION_ID, properties.incidentServiceUrl(),
                properties.connectTimeout(), properties.readTimeout()), properties);
    }
}
