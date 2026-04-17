package com.checkout.payment.gateway.validation;

import com.checkout.payment.gateway.model.PaymentRequest;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.time.YearMonth;

public class FutureExpiryDateValidator implements ConstraintValidator<FutureExpiryDate, PaymentRequest> {

    @Override
    public void initialize(FutureExpiryDate constraintAnnotation) {
        // No initialization needed
    }

    @Override
    public boolean isValid(PaymentRequest request, ConstraintValidatorContext context) {
        if (request.getExpiryMonth() == null || request.getExpiryYear() == null
        || request.getExpiryMonth() < 1 || request.getExpiryMonth() > 12) {
            return true;
        }

        try {
            YearMonth expiryYearMonth = YearMonth.of(request.getExpiryYear(), request.getExpiryMonth());
            YearMonth currentYearMonth = YearMonth.now();

            return expiryYearMonth.isAfter(currentYearMonth);
        } catch (Exception e) {
            return false;
        }
    }
}