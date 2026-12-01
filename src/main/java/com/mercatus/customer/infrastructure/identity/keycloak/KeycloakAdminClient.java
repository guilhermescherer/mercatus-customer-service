package com.mercatus.customer.infrastructure.identity.keycloak;

import java.util.Map;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class KeycloakAdminClient {

    private final RestClient client;

    KeycloakAdminClient(@Qualifier("keycloakAdminRestClient") RestClient client) {
        this.client = client;
    }

    public void disableLogin(String identitySubject) {
        setEnabled(identitySubject, false);
        endSessions(identitySubject);
    }

    public void enableLogin(String identitySubject) {
        setEnabled(identitySubject, true);
    }

    private void endSessions(String identitySubject) {
        client.post()
                .uri("/users/{id}/logout", identitySubject)
                .retrieve()
                .onStatus(status -> status.value() == HttpStatus.NOT_FOUND.value(), (request, response) -> {
                    throw new IdentityUserNotFoundException(identitySubject);
                })
                .toBodilessEntity();
    }

    private void setEnabled(String identitySubject, boolean enabled) {
        client.put()
                .uri("/users/{id}", identitySubject)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("enabled", enabled))
                .retrieve()
                .onStatus(status -> status.value() == HttpStatus.NOT_FOUND.value(), (request, response) -> {
                    throw new IdentityUserNotFoundException(identitySubject);
                })
                .toBodilessEntity();
    }
}
