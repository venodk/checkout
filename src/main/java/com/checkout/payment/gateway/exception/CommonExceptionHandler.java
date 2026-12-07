package com.checkout.payment.gateway.exception;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.model.ErrorResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

import java.util.List;
import java.util.stream.Collectors;

@ControllerAdvice
public class CommonExceptionHandler {

  private static final Logger LOG = LoggerFactory.getLogger(CommonExceptionHandler.class);

  @ExceptionHandler(EventProcessingException.class)
  public ResponseEntity<ErrorResponse> handleException(EventProcessingException ex) {
    LOG.error("EventProcessingException happened", ex);
    return new ResponseEntity<>(new ErrorResponse(ex.getMessage()),
        HttpStatus.NOT_FOUND);
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ErrorResponse> handleValidationExceptions(MethodArgumentNotValidException ex) {
    LOG.error("MethodArgumentNotValidException happened", ex);

    List<String> errors = ex.getBindingResult().getAllErrors().stream()
        .map(error -> {
            if (error instanceof FieldError) {
                return ((FieldError) error).getField() + ": " + error.getDefaultMessage();
            }
            return error.getDefaultMessage();
        })
        .collect(Collectors.toList());

    ErrorResponse errorResponse = new ErrorResponse(PaymentStatus.REJECTED, "Validation failed", errors);
    return new ResponseEntity<>(errorResponse, HttpStatus.BAD_REQUEST);
  }

  @ExceptionHandler(AcquiringBankUnavailableException.class)
  public ResponseEntity<ErrorResponse> handleBankUnavailable(AcquiringBankUnavailableException ex) {
      LOG.error("AcquiringBankUnavailableException happened", ex);
      ErrorResponse errorResponse = new ErrorResponse(PaymentStatus.DECLINED, "Acquiring bank is currently unavailable");
      return new ResponseEntity<>(errorResponse, HttpStatus.SERVICE_UNAVAILABLE);
  }

  // Generic exception handler for other issues
  @ExceptionHandler(Exception.class)
  public ResponseEntity<ErrorResponse> handleAllExceptions(Exception ex) {
    LOG.error("Exception happened", ex);
    return new ResponseEntity<>(new ErrorResponse(PaymentStatus.REJECTED, ex.getMessage()), HttpStatus.INTERNAL_SERVER_ERROR);
  }
}
