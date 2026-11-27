package com.mercatus.customer.application.customer.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.mercatus.customer.application.customer.port.out.CustomerRepository;
import com.mercatus.customer.application.customer.port.out.LoginAccessPublisher;
import com.mercatus.customer.application.customer.usecase.support.CustomerAccess;
import com.mercatus.customer.domain.customer.Customer;
import com.mercatus.customer.domain.customer.Status;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ChangeCustomerStatusServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-27T12:00:00Z");

    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final LoginAccessPublisher loginAccess = mock(LoginAccessPublisher.class);
    private final ChangeCustomerStatusService service = new ChangeCustomerStatusService(
            customers, new CustomerAccess(customers), Clock.fixed(NOW, ZoneOffset.UTC), loginAccess);

    @Test
    void deactivationPublishesDisableLogin() {
        Customer customer = Customer.create(UUID.randomUUID(), "login-1", "Joao", "joao@x.com", null, NOW);
        stub(customer);

        assertThat(service.deactivate(customer.id()).status()).isEqualTo(Status.INACTIVE);

        verify(loginAccess).disableLogin("login-1");
    }

    @Test
    void activationPublishesEnableLogin() {
        Customer customer = Customer.create(UUID.randomUUID(), "login-1", "Joao", "joao@x.com", null, NOW);
        stub(customer);

        service.activate(customer.id());

        verify(loginAccess).enableLogin("login-1");
    }

    @Test
    void customerWithoutLoginIdentityPublishesNothing() {
        Customer legacy = Customer.reconstitute(UUID.randomUUID(), null, "Joao", "joao@x.com", null, Status.ACTIVE,
                List.of(), NOW, NOW, 0L);
        stub(legacy);

        service.deactivate(legacy.id());

        verifyNoInteractions(loginAccess);
    }

    private void stub(Customer customer) {
        when(customers.findById(customer.id())).thenReturn(Optional.of(customer));
        when(customers.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }
}
