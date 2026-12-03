package com.example.orderservice.dto;

import com.example.orderservice.entity.Customer;

import java.time.Instant;

public record CustomerResponse(
        Long id,
        String email,
        String fullName,
        Instant createdAt
) {
    public static CustomerResponse from(Customer customer) {
        return new CustomerResponse(
                customer.getId(),
                customer.getEmail(),
                customer.getFullName(),
                customer.getCreatedAt()
        );
    }
}
