package com.mercatus.customer.infrastructure.identity.keycloak;

import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("customer.identity")
public record IdentityProviderProperties(@NotNull URI adminUrl, @NotNull Duration connectTimeout,
        @NotNull Duration readTimeout) {
}
