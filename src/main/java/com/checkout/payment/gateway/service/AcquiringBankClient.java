package com.checkout.payment.gateway.service;

import com.checkout.payment.gateway.model.AcquiringBankRequest;
import com.checkout.payment.gateway.model.AcquiringBankResponse;
import reactor.core.publisher.Mono;

public interface AcquiringBankClient {

    Mono<AcquiringBankResponse> processPayment(AcquiringBankRequest request);
}