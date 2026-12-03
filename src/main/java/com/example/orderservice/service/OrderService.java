package com.example.orderservice.service;

import com.example.orderservice.dto.CreateOrderRequest;
import com.example.orderservice.dto.OrderResponse;
import com.example.orderservice.dto.PageResponse;
import com.example.orderservice.entity.Customer;
import com.example.orderservice.entity.Order;
import com.example.orderservice.entity.OrderStatus;
import com.example.orderservice.exception.CustomerNotFoundException;
import com.example.orderservice.exception.DuplicateResourceException;
import com.example.orderservice.exception.OrderNotFoundException;
import com.example.orderservice.repository.CustomerRepository;
import com.example.orderservice.repository.OrderRepository;
import com.example.orderservice.repository.OrderSpecifications;
import com.example.orderservice.dto.PaymentEvent;
import com.example.orderservice.dto.PaymentEventStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class OrderService {


    private static final Logger log = LoggerFactory.getLogger(OrderService.class);
    private static final int DEFAULT_PAGE = 0;
    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;

    private final OrderRepository orderRepository;
    private final CustomerRepository customerRepository;

    public OrderService(OrderRepository orderRepository, CustomerRepository customerRepository) {
        this.orderRepository = orderRepository;
        this.customerRepository = customerRepository;
    }


    @Transactional
    public void processPaymentEvent(PaymentEvent event) {
        validatePaymentEvent(event);

        Order order = orderRepository.findById(event.orderId())
                .orElseThrow(() -> new OrderNotFoundException(event.orderId()));

        OrderStatus targetStatus = mapToOrderStatus(event.status());
        OrderStatus currentStatus = order.getStatus();

        if (currentStatus.isTerminal()) {
            if (currentStatus == targetStatus) {
                log.warn(
                        "Duplicate payment event ignored: eventId={}, orderId={}, status={}",
                        event.eventId(), event.orderId(), currentStatus
                );
            } else {
                log.warn(
                        "Conflicting payment event for terminal order ignored: eventId={}, orderId={}, currentStatus={}, incomingEventStatus={}",
                        event.eventId(), event.orderId(), currentStatus, event.status()
                );
            }
            return;
        }

        order.updateStatus(targetStatus);
        log.info(
                "Order status updated: eventId={}, orderId={}, {} -> {}",
                event.eventId(), event.orderId(), currentStatus, targetStatus
        );
    }

    private void validatePaymentEvent(PaymentEvent event) {
        if (event == null) {
            throw new IllegalArgumentException("PaymentEvent payload must not be null");
        }
        if (event.eventId() == null) {
            throw new IllegalArgumentException("PaymentEvent.eventId must not be null");
        }
        if (event.orderId() == null) {
            throw new IllegalArgumentException("PaymentEvent.orderId must not be null");
        }
        if (event.status() == null) {
            throw new IllegalArgumentException("PaymentEvent.status must not be null");
        }
        if (event.occurredAt() == null) {
            throw new IllegalArgumentException("PaymentEvent.occurredAt must not be null");
        }
    }

    private OrderStatus mapToOrderStatus(PaymentEventStatus eventStatus) {
        return switch (eventStatus) {
            case SUCCEEDED -> OrderStatus.PAID;
            case FAILED -> OrderStatus.CANCELLED;
        };
    }


    @Transactional
    public OrderResponse createOrder(CreateOrderRequest request) {
        String externalId = request.externalId().trim();

        if (orderRepository.existsByExternalId(externalId)) {
            throw new DuplicateResourceException(
                    "Order with externalId '" + externalId + "' already exists"
            );
        }

        Customer customer = customerRepository.findById(request.customerId())
                .orElseThrow(() -> new CustomerNotFoundException(request.customerId()));

        Order order = new Order(externalId, customer, request.amount(), request.currency());
        Order saved = orderRepository.save(order);
        return OrderResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrderById(UUID id) {
        return orderRepository.findById(id)
                .map(OrderResponse::from)
                .orElseThrow(() -> new OrderNotFoundException(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> getOrders(
            OrderStatus status,
            Long customerId,
            int page,
            int size
    ) {
        int safePage = Math.max(page, DEFAULT_PAGE);
        int safeSize = size <= 0 ? DEFAULT_SIZE : Math.min(size, MAX_PAGE_SIZE);

        Pageable pageable = PageRequest.of(
                safePage,
                safeSize,
                Sort.by(Sort.Direction.DESC, "createdAt")
        );

        Page<OrderResponse> ordersPage = orderRepository
                .findAll(OrderSpecifications.withFilters(status, customerId), pageable)
                .map(OrderResponse::from);

        return PageResponse.from(ordersPage);
    }
}
