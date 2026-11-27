package com.mercatus.customer.application.customer;

import static org.assertj.core.api.Assertions.assertThat;

import com.mercatus.customer.application.customer.port.in.Requester;
import org.junit.jupiter.api.Test;

class RequesterTest {

    @Test
    void ownerCanAccessOwnData() {
        assertThat(new Requester("login-1", false).canAccess("login-1")).isTrue();
    }

    @Test
    void customerCannotAccessDataOfAnotherLogin() {
        assertThat(new Requester("login-2", false).canAccess("login-1")).isFalse();
    }

    @Test
    void customerCannotAccessDataWithoutOwner() {
        assertThat(new Requester("login-1", false).canAccess(null)).isFalse();
    }

    @Test
    void privilegedRequesterAccessesAnyData() {
        assertThat(new Requester("operator", true).canAccess("login-1")).isTrue();
        assertThat(new Requester("operator", true).canAccess(null)).isTrue();
    }
}
