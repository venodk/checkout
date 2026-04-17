package com.checkout.payment.gateway.service;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.exception.EventProcessingException;
import com.checkout.payment.gateway.model.*;
import com.checkout.payment.gateway.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {

    private final PaymentRepository paymentRepository;
    private final AcquiringBankClient acquiringBankClient;

    @Override
    public PaymentResponse processPayment(PaymentRequest paymentRequest) {
        // 1. Generate Payment ID and store initial details
        String paymentId = UUID.randomUUID().toString();
        PaymentDetails paymentDetails = buildPaymentDetails(paymentId, paymentRequest);
        paymentRepository.save(paymentDetails);

        // 2. Call Acquiring Bank
        AcquiringBankRequest bankRequest = buildAcquiringBankRequest(paymentRequest);
        AcquiringBankResponse bankResponse = acquiringBankClient.processPayment(bankRequest);

        // 3. Update payment status based on bank response
        updatePaymentDetails(paymentDetails, bankResponse);
        paymentRepository.save(paymentDetails);

        // 4. Return response to merchant
        return buildPaymentResponse(paymentDetails);
    }

    @Override
    public PaymentResponse getPayment(String paymentId) {
        return paymentRepository.findById(paymentId)
                .map(this::buildPaymentResponse)
            .orElseThrow(() -> new EventProcessingException("Payment id not found"));
    }

    private PaymentDetails buildPaymentDetails(String paymentId, PaymentRequest request) {
        return PaymentDetails.builder()
                .id(paymentId)
                .cardNumber(request.getCardNumber())
                .expiryMonth(request.getExpiryMonth())
                .expiryYear(request.getExpiryYear())
                .currency(request.getCurrency())
                .amount(request.getAmount())
                .cvv(request.getCvv())
                .status(PaymentStatus.REJECTED) // Default to REJECTED until bank is called
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }

    private AcquiringBankRequest buildAcquiringBankRequest(PaymentRequest request) {
        String expiryDate = String.format("%02d/%d", request.getExpiryMonth(), request.getExpiryYear());
        return AcquiringBankRequest.builder()
                .cardNumber(request.getCardNumber())
                .expiryDate(expiryDate)
                .currency(request.getCurrency())
                .amount(request.getAmount())
                .cvv(request.getCvv())
                .build();
    }

    private void updatePaymentDetails(PaymentDetails paymentDetails, AcquiringBankResponse bankResponse) {
        paymentDetails.setStatus(bankResponse.isAuthorized() ? PaymentStatus.AUTHORIZED : PaymentStatus.DECLINED);
        paymentDetails.setAuthorizationCode(bankResponse.getAuthorizationCode());
        paymentDetails.setUpdatedAt(LocalDateTime.now());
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