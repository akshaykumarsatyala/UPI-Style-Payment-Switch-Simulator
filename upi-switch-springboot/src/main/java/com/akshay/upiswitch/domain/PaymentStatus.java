package com.akshay.upiswitch.domain;

public enum PaymentStatus {
    INITIATED,
    RETRY_PENDING,
    SETTLED,
    FAILED,
    REVERSED
}
