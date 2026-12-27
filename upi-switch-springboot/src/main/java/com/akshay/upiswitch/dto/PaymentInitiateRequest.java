package com.akshay.upiswitch.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public class PaymentInitiateRequest {
    @NotBlank(message = "clientTxnId is required (idempotency key from client)")
    @Size(max = 80)
    @Pattern(regexp = "^[A-Za-z0-9._:-]+$", message = "clientTxnId may only contain letters, digits, ., _, :, -")
    private String clientTxnId;

    @NotBlank(message = "payerVpa is required")
    @Size(max = 120)
    @Pattern(regexp = "^[a-zA-Z0-9._-]{2,64}@[a-zA-Z0-9.-]{2,32}$", message = "payerVpa must be a valid UPI handle")
    private String payerVpa;

    @NotBlank(message = "payeeVpa is required")
    @Size(max = 120)
    @Pattern(regexp = "^[a-zA-Z0-9._-]{2,64}@[a-zA-Z0-9.-]{2,32}$", message = "payeeVpa must be a valid UPI handle")
    private String payeeVpa;

    @NotNull(message = "amount is required")
    @DecimalMin(value = "1.00", message = "amount must be at least 1.00 INR")
    @DecimalMax(value = "10000000.00", message = "amount exceeds switch single-transaction limit")
    @Digits(integer = 8, fraction = 2, message = "amount must have at most 2 decimal places")
    private BigDecimal amount;

    @Size(max = 200)
    private String note;

    @Size(max = 120)
    @Pattern(regexp = "^[A-Za-z0-9._:-]*$", message = "idempotencyKey contains invalid characters")
    private String idempotencyKey;

    public String getClientTxnId() { return clientTxnId; }
    public void setClientTxnId(String clientTxnId) { this.clientTxnId = clientTxnId; }
    public String getPayerVpa() { return payerVpa; }
    public void setPayerVpa(String payerVpa) { this.payerVpa = payerVpa; }
    public String getPayeeVpa() { return payeeVpa; }
    public void setPayeeVpa(String payeeVpa) { this.payeeVpa = payeeVpa; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
}
