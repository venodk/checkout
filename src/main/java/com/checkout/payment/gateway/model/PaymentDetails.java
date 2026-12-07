package com.checkout.payment.gateway.model;

import com.checkout.payment.gateway.enums.PaymentStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.beans.Transient;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentDetails {

    private String id;
    private String cardNumber;
    private Integer expiryMonth;
    private Integer expiryYear;
    private String currency;
    private Integer amount;
    private String cvv;
    private PaymentStatus status;
    private String authorizationCode;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    // A transient field to hold the bank's response during the reactive chain
    private transient AcquiringBankResponse bankResponse;

    @Transient
    public AcquiringBankResponse getBankResponse() {
        return bankResponse;
    }
}