package com.checkout.payment.gateway.model;

import com.checkout.payment.gateway.validation.FutureExpiryDate;
import com.checkout.payment.gateway.validation.ValidCurrency;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FutureExpiryDate
public class PaymentRequest {

    @NotBlank(message = "Card number is required")
    @Size(min = 14, max = 19, message = "Card number must be between 14 and 19 characters long")
    @Pattern(regexp = "\\d+", message = "Card number must only contain numeric characters")
    private String cardNumber;

    @NotNull(message = "Expiry month is required")
    @Min(value = 1, message = "Expiry month must be between 1 and 12")
    @Max(value = 12, message = "Expiry month must be between 1 and 12")
    private Integer expiryMonth;

    @NotNull(message = "Expiry year is required")
    private Integer expiryYear;

    @NotBlank(message = "Currency is required")
    @Size(min = 3, max = 3, message = "Currency must be 3 characters")
    @ValidCurrency
    private String currency;

    @NotNull(message = "Amount is required")
    private Integer amount;

    @NotBlank(message = "CVV is required")
    @Size(min = 3, max = 4, message = "CVV must be 3-4 characters long")
    @Pattern(regexp = "\\d+", message = "CVV must only contain numeric characters")
    private String cvv;
}