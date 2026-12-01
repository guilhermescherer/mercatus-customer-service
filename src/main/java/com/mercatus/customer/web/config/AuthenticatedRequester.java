package com.mercatus.customer.web.config;

import com.mercatus.customer.application.customer.port.in.Requester;
import java.util.Set;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

public final class AuthenticatedRequester {

    private static final Set<String> PRIVILEGED_AUTHORITIES = Set.of("ROLE_OPERATOR", "ROLE_SERVICE");
    private static final String EMAIL_CLAIM = "email";

    private AuthenticatedRequester() {
    }

    public static Requester of(Authentication authentication) {
        boolean privileged = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(PRIVILEGED_AUTHORITIES::contains);
        return new Requester(authentication.getName(), privileged);
    }

    public static String email(Authentication authentication) {
        if (authentication instanceof JwtAuthenticationToken token) {
            return token.getToken().getClaimAsString(EMAIL_CLAIM);
        }
        return null;
    }
}
