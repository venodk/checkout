package com.checkout.payment.gateway.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.*;

@Documented
@Constraint(validatedBy = FutureExpiryDateValidator.class)
@Target({ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface FutureExpiryDate {
    String message() default "Expiry date must be in the future";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}