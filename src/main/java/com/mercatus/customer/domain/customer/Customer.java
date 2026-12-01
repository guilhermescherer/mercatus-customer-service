package com.mercatus.customer.domain.customer;

import com.mercatus.customer.domain.exception.AddressNotFoundException;
import com.mercatus.customer.domain.exception.DomainRuleException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class Customer {

    private final UUID id;
    private final String identitySubject;
    private String name;
    private Email email;
    private String phone;
    private Status status;
    private final List<Address> addresses;
    private final Instant createdAt;
    private Instant updatedAt;
    private Long version;

    private Customer(
            UUID id,
            String identitySubject,
            String name,
            Email email,
            String phone,
            Status status,
            List<Address> addresses,
            Instant createdAt,
            Instant updatedAt,
            Long version) {
        this.id = id;
        this.identitySubject = identitySubject;
        this.name = name;
        this.email = email;
        this.phone = phone;
        this.status = status;
        this.addresses = new ArrayList<>(addresses);
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.version = version;
    }

    public static Customer create(UUID id, String identitySubject, String name, String email, String phone,
            Instant now) {
        return new Customer(
                id,
                requireIdentitySubject(identitySubject),
                requireName(name),
                Email.of(email),
                normalizePhone(phone),
                Status.ACTIVE,
                new ArrayList<>(),
                now,
                now,
                null);
    }

    public static Customer reconstitute(
            UUID id,
            String identitySubject,
            String name,
            String email,
            String phone,
            Status status,
            List<Address> addresses,
            Instant createdAt,
            Instant updatedAt,
            Long version) {
        return new Customer(id, identitySubject, name, Email.of(email), phone, status, addresses, createdAt,
                updatedAt, version);
    }

    public void update(String name, String email, String phone, Instant now) {
        this.name = requireName(name);
        this.email = Email.of(email);
        this.phone = normalizePhone(phone);
        touch(now);
    }

    public boolean refreshEmail(String email, Instant now) {
        Email refreshed = Email.of(email);
        if (refreshed.equals(this.email)) {
            return false;
        }
        this.email = refreshed;
        touch(now);
        return true;
    }

    public void activate(Instant now) {
        this.status = Status.ACTIVE;
        touch(now);
    }

    public void deactivate(Instant now) {
        this.status = Status.INACTIVE;
        touch(now);
    }

    public Address addAddress(
            UUID addressId,
            String zipCode,
            String street,
            String number,
            String complement,
            String district,
            String city,
            String state,
            boolean asDefault,
            Instant now) {
        boolean makeDefault = asDefault || addresses.isEmpty();
        Address address = Address.create(
                addressId, zipCode, street, number, complement, district, city, state, makeDefault);
        if (makeDefault) {
            clearDefaults();
        }
        addresses.add(address);
        touch(now);
        return address;
    }

    public Address updateAddress(
            UUID addressId,
            String zipCode,
            String street,
            String number,
            String complement,
            String district,
            String city,
            String state,
            Instant now) {
        Address address = requireAddress(addressId);
        address.update(zipCode, street, number, complement, district, city, state);
        touch(now);
        return address;
    }

    public void removeAddress(UUID addressId, Instant now) {
        Address address = requireAddress(addressId);
        addresses.remove(address);
        if (address.isDefault()) {
            addresses.stream().findFirst().ifPresent(Address::markDefault);
        }
        touch(now);
    }

    public void setDefaultAddress(UUID addressId, Instant now) {
        Address address = requireAddress(addressId);
        clearDefaults();
        address.markDefault();
        touch(now);
    }

    public Optional<Address> defaultAddress() {
        return addresses.stream().filter(Address::isDefault).findFirst();
    }

    private Address requireAddress(UUID addressId) {
        return addresses.stream()
                .filter(address -> address.id().equals(addressId))
                .findFirst()
                .orElseThrow(() -> new AddressNotFoundException("Address not found: " + addressId));
    }

    private void clearDefaults() {
        addresses.forEach(Address::unmarkDefault);
    }

    private void touch(Instant now) {
        this.updatedAt = now;
    }

    private static String requireIdentitySubject(String identitySubject) {
        if (identitySubject == null || identitySubject.isBlank()) {
            throw new DomainRuleException("Customer must be linked to a login identity");
        }
        return identitySubject;
    }

    private static String requireName(String name) {
        if (name == null || name.isBlank()) {
            throw new DomainRuleException("Customer name must not be blank");
        }
        return name.trim();
    }

    private static String normalizePhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        return phone.trim();
    }

    public UUID id() {
        return id;
    }

    public String identitySubject() {
        return identitySubject;
    }

    public String name() {
        return name;
    }

    public Email email() {
        return email;
    }

    public String phone() {
        return phone;
    }

    public Status status() {
        return status;
    }

    public List<Address> addresses() {
        return List.copyOf(addresses);
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public Long version() {
        return version;
    }
}
