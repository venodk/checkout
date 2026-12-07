package com.checkout.payment.gateway.repository;

import com.checkout.payment.gateway.model.PaymentDetails;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class InMemoryPaymentRepository implements PaymentRepository {

    private final Map<String, PaymentDetails> payments = new ConcurrentHashMap<>();

    @Override
    public Mono<PaymentDetails> save(PaymentDetails paymentDetails) {
        payments.put(paymentDetails.getId(), paymentDetails);
        return Mono.just(paymentDetails);
    }

    @Override
    public Mono<PaymentDetails> findById(String id) {
        return Mono.justOrEmpty(payments.get(id));
    }
}