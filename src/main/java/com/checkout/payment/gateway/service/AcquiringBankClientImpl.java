package com.checkout.payment.gateway.service;

import com.checkout.payment.gateway.exception.AcquiringBankUnavailableException;
import com.checkout.payment.gateway.model.AcquiringBankRequest;
import com.checkout.payment.gateway.model.AcquiringBankResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Service
public class AcquiringBankClientImpl implements AcquiringBankClient {

    private static final Logger LOG = LoggerFactory.getLogger(AcquiringBankClientImpl.class);
    private final WebClient webClient;

    public AcquiringBankClientImpl(@Qualifier("bankWebClient") WebClient webClient) {
        this.webClient = webClient;
    }

    @Override
    public Mono<AcquiringBankResponse> processPayment(AcquiringBankRequest request) {
        return webClient.post()
                .uri("/payments") // Assuming the endpoint is /payments at the bank
                .bodyValue(request)
                .retrieve()
                .onStatus(status -> status.equals(HttpStatus.SERVICE_UNAVAILABLE),
                        clientResponse -> Mono.error(new AcquiringBankUnavailableException("Acquiring bank returned 503")))
                .bodyToMono(AcquiringBankResponse.class)
                .doOnError(e -> LOG.error("Bank call failed with error: {}", e.getMessage()))
                .onErrorResume(e -> {
                    // For any error (including our custom 503 exception), treat as declined
                    if (e instanceof AcquiringBankUnavailableException) {
                        return Mono.error(e); // Re-throw the custom exception to be handled by the service
                    }
                    return Mono.just(AcquiringBankResponse.builder()
                            .authorized(false)
                            .authorizationCode(null)
                            .build());
                });
    }
}