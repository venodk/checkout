package com.checkout.payment.gateway.service;

import com.checkout.payment.gateway.model.PaymentRequest;
import com.checkout.payment.gateway.model.PaymentResponse;
import reactor.core.publisher.Mono;

public interface PaymentService {

    Mono<PaymentResponse> processPayment(PaymentRequest paymentRequest);

    Mono<PaymentResponse> getPayment(String paymentId);
}