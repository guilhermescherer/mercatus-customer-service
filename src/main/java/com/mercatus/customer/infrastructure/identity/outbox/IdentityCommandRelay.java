package com.mercatus.customer.infrastructure.identity.outbox;

import com.mercatus.customer.infrastructure.identity.keycloak.IdentityUserNotFoundException;
import com.mercatus.customer.infrastructure.identity.keycloak.KeycloakAdminClient;
import java.time.Clock;
import java.util.HashSet;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class IdentityCommandRelay {

    private static final Logger log = LoggerFactory.getLogger(IdentityCommandRelay.class);

    private final IdentityCommandJpaRepository commands;
    private final KeycloakAdminClient keycloak;
    private final Clock clock;
    private final int batchSize;

    IdentityCommandRelay(IdentityCommandJpaRepository commands, KeycloakAdminClient keycloak, Clock clock,
            @Value("${customer.identity.relay.batch-size:50}") int batchSize) {
        this.commands = commands;
        this.keycloak = keycloak;
        this.clock = clock;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${customer.identity.relay.interval-ms:5000}",
            initialDelayString = "${customer.identity.relay.interval-ms:5000}")
    public void relay() {
        Set<String> blockedSubjects = new HashSet<>();
        for (IdentityCommandEntity command : commands.findPending(PageRequest.of(0, batchSize))) {
            if (blockedSubjects.contains(command.identitySubject())) {
                continue;
            }
            try {
                send(command);
                command.markSent(clock.instant());
                log.info("Identity command {} {} sent", command.id(), command.type());
            } catch (IdentityUserNotFoundException ex) {
                command.markDiscarded(clock.instant(), ex.getMessage());
                log.warn("Identity command {} {} discarded: login identity not found", command.id(), command.type());
            } catch (RuntimeException ex) {
                command.markFailed(ex.getClass().getSimpleName() + ": " + ex.getMessage());
                blockedSubjects.add(command.identitySubject());
                log.warn("Identity command {} {} failed on attempt {}: {}", command.id(), command.type(),
                        command.attempts(), ex.getMessage());
            }
            commands.save(command);
        }
    }

    private void send(IdentityCommandEntity command) {
        switch (command.type()) {
            case DISABLE_LOGIN -> keycloak.disableLogin(command.identitySubject());
            case ENABLE_LOGIN -> keycloak.enableLogin(command.identitySubject());
        }
    }
}
