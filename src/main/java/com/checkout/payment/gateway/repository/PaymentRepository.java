package com.checkout.payment.gateway.repository;

import com.checkout.payment.gateway.model.PaymentDetails;

import java.util.Optional;

public interface PaymentRepository {

    PaymentDetails save(PaymentDetails paymentDetails);

    Optional<PaymentDetails> findById(String id);

    void remove(String id);
}