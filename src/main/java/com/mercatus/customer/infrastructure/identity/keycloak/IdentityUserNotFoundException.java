package com.mercatus.customer.infrastructure.identity.keycloak;

public class IdentityUserNotFoundException extends RuntimeException {

    public IdentityUserNotFoundException(String identitySubject) {
        super("Login identity not found: " + identitySubject);
    }
}
