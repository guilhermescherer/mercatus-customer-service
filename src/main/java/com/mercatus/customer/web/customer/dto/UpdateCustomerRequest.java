package com.mercatus.customer.web.customer.dto;

import jakarta.validation.constraints.NotBlank;

public record UpdateCustomerRequest(
        @NotBlank String name,
        String phone,
        long version) {
}
