package com.checkout.payment.gateway.model;

import com.checkout.payment.gateway.enums.PaymentStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentResponse {

    private String id;
    private PaymentStatus status;
    private String lastFourCardDigits;
    private Integer expiryMonth;
    private Integer expiryYear;
    private String currency;
    private Integer amount;
}