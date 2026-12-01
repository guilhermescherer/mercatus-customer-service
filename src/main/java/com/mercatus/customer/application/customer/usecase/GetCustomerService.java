package com.mercatus.customer.application.customer.usecase;

import com.mercatus.customer.application.customer.port.in.GetCustomerUseCase;
import com.mercatus.customer.application.customer.port.in.Requester;
import com.mercatus.customer.application.customer.port.out.CustomerRepository;
import com.mercatus.customer.application.customer.usecase.support.CustomerAccess;
import com.mercatus.customer.application.exception.StateConflictException;
import com.mercatus.customer.domain.customer.Customer;
import com.mercatus.customer.domain.exception.DuplicateEmailException;
import java.time.Clock;
import java.util.UUID;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class GetCustomerService implements GetCustomerUseCase {

    private final CustomerAccess gateway;
    private final CustomerRepository customerRepository;
    private final Clock clock;

    GetCustomerService(CustomerAccess gateway, CustomerRepository customerRepository, Clock clock) {
        this.gateway = gateway;
        this.customerRepository = customerRepository;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public Customer get(UUID id, Requester requester) {
        return gateway.requireAccessible(id, requester);
    }

    @Override
    @Transactional
    public Customer getOwn(Requester requester, String loginEmail) {
        Customer customer = gateway.requireOwn(requester);
        if (loginEmail == null || !customer.refreshEmail(loginEmail, clock.instant())) {
            return customer;
        }
        if (customerRepository.existsByEmail(customer.email())) {
            throw new StateConflictException("Customer email already exists: " + customer.email().value());
        }
        try {
            return customerRepository.save(customer);
        } catch (DuplicateEmailException | OptimisticLockingFailureException ex) {
            throw new StateConflictException("Customer was modified concurrently");
        }
    }
}
