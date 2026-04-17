package com.checkout.payment.gateway.model;

import com.checkout.payment.gateway.enums.PaymentStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErrorResponse {

  private String message;
  private PaymentStatus status;
  private List<String> errors; // New field to hold multiple error messages

  public ErrorResponse(String message) {
    this.message = message;
  }

  public ErrorResponse(PaymentStatus status, String message) {
    this.message = message;
    this.status = status;
  }

  public ErrorResponse(PaymentStatus status, String message, List<String> errors) {
    this.message = message;
    this.status = status;
    this.errors = errors;
  }
}
