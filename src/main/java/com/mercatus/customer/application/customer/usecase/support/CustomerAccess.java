package com.mercatus.customer.application.customer.usecase.support;

import com.mercatus.customer.application.customer.port.in.Requester;
import com.mercatus.customer.application.customer.port.out.CustomerRepository;
import com.mercatus.customer.application.exception.ResourceNotFoundException;
import com.mercatus.customer.application.exception.StateConflictException;
import com.mercatus.customer.domain.customer.Customer;

import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class CustomerAccess {

    private final CustomerRepository customerRepository;

    public CustomerAccess(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    public Customer require(UUID id) {
        return customerRepository.findById(id).orElseThrow(() -> notFound(id));
    }

    public Customer requireAccessible(UUID id, Requester requester) {
        Customer customer = require(id);
        if (!requester.canAccess(customer.identitySubject())) {
            throw notFound(id);
        }
        return customer;
    }

    public Customer requireOwn(Requester requester) {
        return customerRepository.findByIdentitySubject(requester.subject())
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found for this login"));
    }

    private static ResourceNotFoundException notFound(UUID id) {
        return new ResourceNotFoundException("Customer not found: " + id);
    }

    public void checkVersion(Long current, long expected) {
        if (current == null || current != expected) {
            throw new StateConflictException("Version conflict for customer");
        }
    }
}
