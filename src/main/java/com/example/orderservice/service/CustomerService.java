package com.example.orderservice.service;

import com.example.orderservice.dto.CreateCustomerRequest;
import com.example.orderservice.dto.CustomerResponse;
import com.example.orderservice.entity.Customer;
import com.example.orderservice.exception.CustomerNotFoundException;
import com.example.orderservice.exception.DuplicateResourceException;
import com.example.orderservice.repository.CustomerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;

    public CustomerService(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    @Transactional
    public CustomerResponse createCustomer(CreateCustomerRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);

        if (customerRepository.existsByEmail(normalizedEmail)) {
            throw new DuplicateResourceException(
                    "Customer with email '" + normalizedEmail + "' already exists"
            );
        }

        Customer customer = new Customer(normalizedEmail, request.fullName().trim());
        Customer saved = customerRepository.save(customer);
        return CustomerResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public CustomerResponse getCustomerById(Long id) {
        return customerRepository.findById(id)
                .map(CustomerResponse::from)
                .orElseThrow(() -> new CustomerNotFoundException(id));
    }
}
