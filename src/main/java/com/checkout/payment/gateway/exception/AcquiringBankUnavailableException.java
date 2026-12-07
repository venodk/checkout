package com.checkout.payment.gateway.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(value = HttpStatus.SERVICE_UNAVAILABLE, reason = "Acquiring bank is currently unavailable")
public class AcquiringBankUnavailableException extends RuntimeException {
    public AcquiringBankUnavailableException(String message) {
        super(message);
    }
}