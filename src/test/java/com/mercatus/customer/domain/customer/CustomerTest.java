package com.mercatus.customer.domain.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mercatus.customer.domain.exception.AddressNotFoundException;
import java.time.Instant;
import java.util.UUID;
import com.mercatus.customer.domain.exception.DomainRuleException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class CustomerTest {

    private static final Instant NOW = Instant.parse("2026-10-27T12:00:00Z");

    private Customer sampleCustomer() {
        return Customer.create(UUID.randomUUID(), "login-1", "Joao", "joao@x.com", "11999999999", NOW);
    }

    private Address addAddress(Customer customer, boolean asDefault) {
        return customer.addAddress(UUID.randomUUID(), "01001-000", "Praca da Se", "100", null, "Se", "Sao Paulo", "SP", asDefault, NOW);
    }

    @Test
    void createsActiveCustomer() {
        assertThat(sampleCustomer().status()).isEqualTo(Status.ACTIVE);
    }

    @Test
    void refreshesEmailOnlyWhenItChanged() {
        Customer customer = sampleCustomer();

        assertThat(customer.refreshEmail("JOAO@X.COM", NOW)).isFalse();
        assertThat(customer.refreshEmail("novo@x.com", NOW)).isTrue();
        assertThat(customer.email().value()).isEqualTo("novo@x.com");
    }

    @Test
    void keepsLoginIdentityLink() {
        assertThat(sampleCustomer().identitySubject()).isEqualTo("login-1");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " ")
    void requiresLoginIdentityOnCreation(String identitySubject) {
        assertThatThrownBy(() -> Customer.create(UUID.randomUUID(), identitySubject, "Joao", "joao@x.com", null, NOW))
                .isInstanceOf(DomainRuleException.class);
    }

    @Test
    void legacyCustomerMayHaveNoLoginIdentity() {
        Customer legacy = Customer.reconstitute(UUID.randomUUID(), null, "Joao", "joao@x.com", null, Status.ACTIVE,
                java.util.List.of(), NOW, NOW, 0L);
        assertThat(legacy.identitySubject()).isNull();
    }

    @Test
    void firstAddressBecomesDefaultEvenWhenNotRequested() {
        Customer customer = sampleCustomer();
        Address address = addAddress(customer, false);
        assertThat(address.isDefault()).isTrue();
        assertThat(customer.defaultAddress()).contains(address);
    }

    @Test
    void settingNewDefaultUnmarksThePrevious() {
        Customer customer = sampleCustomer();
        Address a = addAddress(customer, true);
        Address b = addAddress(customer, true);

        assertThat(b.isDefault()).isTrue();
        assertThat(a.isDefault()).isFalse();
        assertThat(customer.addresses().stream().filter(Address::isDefault).count()).isEqualTo(1);
    }

    @Test
    void setDefaultAddressKeepsAtMostOneDefault() {
        Customer customer = sampleCustomer();
        Address a = addAddress(customer, true);
        Address b = addAddress(customer, false);

        customer.setDefaultAddress(b.id(), NOW);

        assertThat(customer.defaultAddress()).contains(b);
        assertThat(a.isDefault()).isFalse();
        assertThat(customer.addresses().stream().filter(Address::isDefault).count()).isEqualTo(1);
    }

    @Test
    void removingDefaultPromotesAnotherAddress() {
        Customer customer = sampleCustomer();
        Address a = addAddress(customer, true);
        Address b = addAddress(customer, false);

        customer.removeAddress(a.id(), NOW);

        assertThat(customer.addresses()).hasSize(1);
        assertThat(customer.defaultAddress()).contains(b);
    }

    @Test
    void operatingOnUnknownAddressThrowsNotFound() {
        Customer customer = sampleCustomer();
        assertThatThrownBy(() -> customer.setDefaultAddress(UUID.randomUUID(), NOW))
                .isInstanceOf(AddressNotFoundException.class);
    }

    @Test
    void deactivateAndReactivate() {
        Customer customer = sampleCustomer();
        customer.deactivate(NOW);
        assertThat(customer.status()).isEqualTo(Status.INACTIVE);
        customer.activate(NOW);
        assertThat(customer.status()).isEqualTo(Status.ACTIVE);
    }

    @Test
    void updateChangesEmailNormalized() {
        Customer customer = sampleCustomer();
        customer.update("Joao Silva", "NOVO@X.COM", "11988887777", NOW);
        assertThat(customer.email().value()).isEqualTo("novo@x.com");
        assertThat(customer.name()).isEqualTo("Joao Silva");
    }
}
