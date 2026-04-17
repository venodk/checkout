package com.checkout.payment.gateway.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.Arrays;
import java.util.List;

public class CurrencyValidator implements ConstraintValidator<ValidCurrency, String> {

    private static final List<String> ALLOWED_CURRENCIES = Arrays.asList("USD", "EUR", "GBP");

    @Override
    public void initialize(ValidCurrency constraintAnnotation) {
        // No initialization needed
    }

    @Override
    public boolean isValid(String currency, ConstraintValidatorContext context) {
        if (currency == null || currency.trim().isEmpty()) {
            return true;
        }
        return ALLOWED_CURRENCIES.contains(currency);
    }
}