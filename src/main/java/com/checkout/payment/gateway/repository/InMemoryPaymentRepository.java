package com.checkout.payment.gateway.repository;

import com.checkout.payment.gateway.model.PaymentDetails;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class InMemoryPaymentRepository implements PaymentRepository {

    private final Map<String, PaymentDetails> payments = new ConcurrentHashMap<>();

    @Override
    public PaymentDetails save(PaymentDetails paymentDetails) {
        payments.put(paymentDetails.getId(), paymentDetails);
        return paymentDetails;
    }

    @Override
    public Optional<PaymentDetails> findById(String id) {
        return Optional.ofNullable(payments.get(id));
    }

    @Override
    public void remove(String id) {
        payments.remove(id);
    }
}