package com.mercatus.customer.infrastructure.identity.outbox;

import com.mercatus.customer.application.customer.port.out.LoginAccessPublisher;
import java.time.Clock;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
class IdentityCommandOutbox implements LoginAccessPublisher {

    private final IdentityCommandJpaRepository commands;
    private final Clock clock;
    private final Supplier<UUID> identifiers;

    IdentityCommandOutbox(IdentityCommandJpaRepository commands, Clock clock, Supplier<UUID> identifiers) {
        this.commands = commands;
        this.clock = clock;
        this.identifiers = identifiers;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void disableLogin(String identitySubject) {
        enqueue(IdentityCommandType.DISABLE_LOGIN, identitySubject);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void enableLogin(String identitySubject) {
        enqueue(IdentityCommandType.ENABLE_LOGIN, identitySubject);
    }

    private void enqueue(IdentityCommandType type, String identitySubject) {
        commands.save(new IdentityCommandEntity(identifiers.get(), type, identitySubject, clock.instant()));
    }
}
