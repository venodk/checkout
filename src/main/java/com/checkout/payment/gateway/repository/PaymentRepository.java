package com.checkout.payment.gateway.repository;

import com.checkout.payment.gateway.model.PaymentDetails;
import reactor.core.publisher.Mono;

public interface PaymentRepository {

    Mono<PaymentDetails> save(PaymentDetails paymentDetails);

    Mono<PaymentDetails> findById(String id);
}