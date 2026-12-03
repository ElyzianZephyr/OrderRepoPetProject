package com.example.orderservice.entity;

public enum OrderStatus {
    NEW,
    PAID,
    CANCELLED;

    public boolean isTerminal() {
        return this == PAID || this == CANCELLED;
    }
}
