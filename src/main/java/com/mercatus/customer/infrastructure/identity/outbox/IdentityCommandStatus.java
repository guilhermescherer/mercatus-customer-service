package com.mercatus.customer.infrastructure.identity.outbox;

enum IdentityCommandStatus {
    PENDING,
    SENT,
    DISCARDED
}
