package com.mercatus.customer.infrastructure.identity.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "identity_command")
class IdentityCommandEntity {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private IdentityCommandType type;

    @Column(name = "identity_subject", nullable = false)
    private String identitySubject;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private IdentityCommandStatus status;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "last_error")
    private String lastError;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    protected IdentityCommandEntity() {
    }

    IdentityCommandEntity(UUID id, IdentityCommandType type, String identitySubject, Instant createdAt) {
        this.id = id;
        this.type = type;
        this.identitySubject = identitySubject;
        this.status = IdentityCommandStatus.PENDING;
        this.createdAt = createdAt;
    }

    void markSent(Instant now) {
        status = IdentityCommandStatus.SENT;
        processedAt = now;
        lastError = null;
    }

    void markDiscarded(Instant now, String reason) {
        status = IdentityCommandStatus.DISCARDED;
        processedAt = now;
        lastError = reason;
    }

    void markFailed(String reason) {
        attempts++;
        lastError = reason.length() > 500 ? reason.substring(0, 500) : reason;
    }

    UUID id() {
        return id;
    }

    IdentityCommandType type() {
        return type;
    }

    String identitySubject() {
        return identitySubject;
    }

    int attempts() {
        return attempts;
    }
}
