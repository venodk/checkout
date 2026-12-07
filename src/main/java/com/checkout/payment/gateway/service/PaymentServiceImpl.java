package com.checkout.payment.gateway.service;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.exception.AcquiringBankUnavailableException;
import com.checkout.payment.gateway.exception.EventProcessingException;
import com.checkout.payment.gateway.model.*;
import com.checkout.payment.gateway.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {

    private final PaymentRepository paymentRepository;
    private final AcquiringBankClient acquiringBankClient;

    @Override
    public Mono<PaymentResponse> processPayment(PaymentRequest paymentRequest) {
        String paymentId = UUID.randomUUID().toString();
        PaymentDetails paymentDetails = buildInitialPaymentDetails(paymentId, paymentRequest);

        return paymentRepository.save(paymentDetails)
                .flatMap(this::callAcquiringBank)
                .flatMap(this::updatePaymentDetailsFromBankResponse)
                .flatMap(paymentRepository::save)
                .map(this::buildPaymentResponse)
                .onErrorResume(AcquiringBankUnavailableException.class, e ->
                        handleBankUnavailable(paymentDetails, e));
    }

    @Override
    public Mono<PaymentResponse> getPayment(String paymentId) {
        return paymentRepository.findById(paymentId)
                .map(this::buildPaymentResponse)
                .switchIfEmpty(Mono.error(new EventProcessingException("Payment id not found")));
    }

    private Mono<PaymentDetails> callAcquiringBank(PaymentDetails paymentDetails) {
        AcquiringBankRequest bankRequest = buildAcquiringBankRequest(paymentDetails);
        return acquiringBankClient.processPayment(bankRequest)
                .map(bankResponse -> {
                    paymentDetails.setBankResponse(bankResponse); // Temporarily store response
                    return paymentDetails;
                });
    }

    private Mono<PaymentDetails> updatePaymentDetailsFromBankResponse(PaymentDetails paymentDetails) {
        AcquiringBankResponse bankResponse = paymentDetails.getBankResponse();
        paymentDetails.setStatus(bankResponse.isAuthorized() ? PaymentStatus.AUTHORIZED : PaymentStatus.DECLINED);
        paymentDetails.setAuthorizationCode(bankResponse.getAuthorizationCode());
        paymentDetails.setUpdatedAt(LocalDateTime.now());
        return Mono.just(paymentDetails);
    }

    private Mono<PaymentResponse> handleBankUnavailable(PaymentDetails paymentDetails, AcquiringBankUnavailableException ex) {
        paymentDetails.setStatus(PaymentStatus.DECLINED); // Update status internally
        paymentDetails.setUpdatedAt(LocalDateTime.now());
        return paymentRepository.save(paymentDetails)
                .then(Mono.error(ex)); // Re-throw the original exception to be handled by the controller advice
    }

    private PaymentDetails buildInitialPaymentDetails(String paymentId, PaymentRequest request) {
        return PaymentDetails.builder()
                .id(paymentId)
                .cardNumber(request.getCardNumber())
                .expiryMonth(request.getExpiryMonth())
                .expiryYear(request.getExpiryYear())
                .currency(request.getCurrency())
                .amount(request.getAmount())
                .cvv(request.getCvv())
                .status(PaymentStatus.PENDING) // Set initial status to PENDING
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }

    private AcquiringBankRequest buildAcquiringBankRequest(PaymentDetails paymentDetails) {
        String expiryDate = String.format("%02d/%d", paymentDetails.getExpiryMonth(), paymentDetails.getExpiryYear());
        return AcquiringBankRequest.builder()
                .cardNumber(paymentDetails.getCardNumber())
                .expiryDate(expiryDate)
                .currency(paymentDetails.getCurrency())
                .amount(paymentDetails.getAmount())
                .cvv(paymentDetails.getCvv())
                .build();
    }

    private PaymentResponse buildPaymentResponse(PaymentDetails paymentDetails) {
        String lastFourDigits = paymentDetails.getCardNumber().substring(paymentDetails.getCardNumber().length() - 4);
        return PaymentResponse.builder()
                .id(paymentDetails.getId())
                .status(paymentDetails.getStatus())
                .lastFourCardDigits(lastFourDigits)
                .expiryMonth(paymentDetails.getExpiryMonth())
                .expiryYear(paymentDetails.getExpiryYear())
                .currency(paymentDetails.getCurrency())
                .amount(paymentDetails.getAmount())
                .build();
    }
}