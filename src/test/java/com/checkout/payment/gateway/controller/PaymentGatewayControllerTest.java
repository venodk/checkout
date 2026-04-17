package com.checkout.payment.gateway.controller;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.model.AcquiringBankResponse;
import com.checkout.payment.gateway.model.ErrorResponse;
import com.checkout.payment.gateway.model.PaymentRequest;
import com.checkout.payment.gateway.model.PaymentResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.YearMonth;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.client.RestTemplate;

@SpringBootTest
@AutoConfigureMockMvc
class PaymentGatewayControllerTest {

  @Autowired
  private MockMvc mockMvc;
  @Autowired
  private ObjectMapper objectMapper;
  @MockBean
  private RestTemplate restTemplate;

  // --- GET /payments/{paymentId} Tests ---

  @Test
  void getPayment_whenPaymentWithIdDoesNotExist_shouldReturnNotFound() throws Exception {
    mockMvc.perform(get("/payment/" + UUID.randomUUID()))
        .andExpect(status().isNotFound());
  }

  // --- POST /payments Tests (Valid Scenarios) ---

  @Test
  void processPayment_whenValidRequest_shouldReturnOkAndThenRetrievePayment() throws Exception {
    when(restTemplate.postForEntity(eq("http://localhost:8080/payments"), any(), eq(
        AcquiringBankResponse.class)))
        .thenReturn(
            new ResponseEntity<>(new AcquiringBankResponse(true, UUID.randomUUID().toString()),
                HttpStatus.OK));

    PaymentRequest request = PaymentRequest.builder()
        .cardNumber("4111111111112345") // Ends in 5 (odd) for authorized response
        .expiryMonth(YearMonth.now().getMonthValue())
        .expiryYear(YearMonth.now().getYear() + 1)
        .currency("USD")
        .amount(1000)
        .cvv("123")
        .build();

    MvcResult postResult = mockMvc.perform(post("/payment")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isOk())
        .andExpect(content().contentType(MediaType.APPLICATION_JSON))
        .andExpect(jsonPath("$.id").isNotEmpty())
        .andExpect(jsonPath("$.status").value(PaymentStatus.AUTHORIZED.getName()))
        .andExpect(jsonPath("$.lastFourCardDigits").value("2345"))
        .andExpect(jsonPath("$.expiryMonth").value(request.getExpiryMonth()))
        .andExpect(jsonPath("$.expiryYear").value(request.getExpiryYear()))
        .andExpect(jsonPath("$.currency").value(request.getCurrency()))
        .andExpect(jsonPath("$.amount").value(request.getAmount()))
        .andReturn();

    String responseString = postResult.getResponse().getContentAsString();
    PaymentResponse postResponse = objectMapper.readValue(responseString, PaymentResponse.class);
    String paymentId = postResponse.getId();

    mockMvc.perform(get("/payment/" + paymentId)
            .contentType(MediaType.APPLICATION_JSON))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(paymentId))
        .andExpect(jsonPath("$.status").value(PaymentStatus.AUTHORIZED.getName()))
        .andExpect(jsonPath("$.lastFourCardDigits").value("2345"))
        .andExpect(jsonPath("$.expiryMonth").value(request.getExpiryMonth()))
        .andExpect(jsonPath("$.expiryYear").value(request.getExpiryYear()))
        .andExpect(jsonPath("$.currency").value(request.getCurrency()))
        .andExpect(jsonPath("$.amount").value(request.getAmount()));
  }

  @Test
  void processPayment_whenAcquiringBankReturnsDeclined_shouldReturnDeclinedResponse()
      throws Exception {
    when(restTemplate.postForEntity(eq("http://localhost:8080/payments"), any(), eq(
        AcquiringBankResponse.class)))
        .thenReturn(
            new ResponseEntity<>(new AcquiringBankResponse(false, null),
                HttpStatus.OK));
    PaymentRequest request = PaymentRequest.builder()
        .cardNumber("4111111111112344") // Ends in 4 (even) for declined response
        .expiryMonth(YearMonth.now().getMonthValue())
        .expiryYear(YearMonth.now().getYear() + 1)
        .currency("EUR")
        .amount(500)
        .cvv("123")
        .build();

    mockMvc.perform(post("/payment")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").isNotEmpty())
        .andExpect(jsonPath("$.status").value(PaymentStatus.DECLINED.getName()))
        .andExpect(jsonPath("$.lastFourCardDigits").value("2344"))
        .andExpect(jsonPath("$.expiryMonth").value(request.getExpiryMonth()))
        .andExpect(jsonPath("$.expiryYear").value(request.getExpiryYear()))
        .andExpect(jsonPath("$.currency").value(request.getCurrency()))
        .andExpect(jsonPath("$.amount").value(request.getAmount()));
  }

  @Test
  void processPayment_whenAcquiringBankReturnsServiceUnavailable_shouldReturnDeclinedResponse()
      throws Exception {
    when(restTemplate.postForEntity(eq("http://localhost:8080/payments"), any(), eq(
        AcquiringBankResponse.class)))
        .thenReturn(new ResponseEntity<>(null, HttpStatus.SERVICE_UNAVAILABLE));
    PaymentRequest request = PaymentRequest.builder()
        .cardNumber("4111111111112340") // Ends in 0 for service unavailable
        .expiryMonth(YearMonth.now().getMonthValue())
        .expiryYear(YearMonth.now().getYear() + 1)
        .currency("GBP")
        .amount(2000)
        .cvv("123")
        .build();

    mockMvc.perform(post("/payment")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").isNotEmpty())
        .andExpect(jsonPath("$.status").value(
            PaymentStatus.DECLINED.getName())) // Gateway maps 503 to DECLINED
        .andExpect(jsonPath("$.lastFourCardDigits").value("2340"))
        .andExpect(jsonPath("$.expiryMonth").value(request.getExpiryMonth()))
        .andExpect(jsonPath("$.expiryYear").value(request.getExpiryYear()))
        .andExpect(jsonPath("$.currency").value(request.getCurrency()))
        .andExpect(jsonPath("$.amount").value(request.getAmount()));
  }

  // --- POST /payments Tests (Invalid Scenarios - Validation) ---

  @Test
  void processPayment_whenCardNumberIsMissing_shouldReturnBadRequest() throws Exception {
    PaymentRequest request = PaymentRequest.builder()
        .expiryMonth(12)
        .expiryYear(2030)
        .currency("USD")
        .amount(1000)
        .cvv("123")
        .build();

    MvcResult postResult = mockMvc.perform(post("/payment")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(PaymentStatus.REJECTED.getName()))
        .andReturn();

    String responseString = postResult.getResponse().getContentAsString();
    ErrorResponse postResponse = objectMapper.readValue(responseString, ErrorResponse.class);
    assertThat(postResponse.getErrors(), contains("cardNumber: Card number is required"));
  }

  @Test
  void processPayment_whenCardNumberIsTooShort_shouldReturnBadRequest() throws Exception {
    PaymentRequest request = PaymentRequest.builder()
        .cardNumber("1234567890123") // 13 digits
        .expiryMonth(12)
        .expiryYear(2030)
        .currency("USD")
        .amount(1000)
        .cvv("123")
        .build();

    MvcResult postResult = mockMvc.perform(post("/payment")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(PaymentStatus.REJECTED.getName()))
        .andReturn();

    String responseString = postResult.getResponse().getContentAsString();
    ErrorResponse postResponse = objectMapper.readValue(responseString, ErrorResponse.class);
    assertThat(postResponse.getErrors(),
        contains("cardNumber: Card number must be between 14 and 19 characters long"));
  }

  @Test
  void processPayment_whenCardNumberContainsNonNumeric_shouldReturnBadRequest() throws Exception {
    PaymentRequest request = PaymentRequest.builder()
        .cardNumber("123456789012345A")
        .expiryMonth(12)
        .expiryYear(2030)
        .currency("USD")
        .amount(1000)
        .cvv("123")
        .build();

    MvcResult postResult = mockMvc.perform(post("/payment")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(PaymentStatus.REJECTED.getName()))
        .andReturn();

    String responseString = postResult.getResponse().getContentAsString();
    ErrorResponse postResponse = objectMapper.readValue(responseString, ErrorResponse.class);
    assertThat(postResponse.getErrors(),
        contains("cardNumber: Card number must only contain numeric characters"));
  }

  @Test
  void processPayment_whenExpiryMonthIsMissing_shouldReturnBadRequest() throws Exception {
    PaymentRequest request = PaymentRequest.builder()
        .cardNumber("1234567890123456")
        .expiryYear(2030)
        .currency("USD")
        .amount(1000)
        .cvv("123")
        .build();

    MvcResult postResult = mockMvc.perform(post("/payment")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(PaymentStatus.REJECTED.getName()))
        .andReturn();

    String responseString = postResult.getResponse().getContentAsString();
    ErrorResponse postResponse = objectMapper.readValue(responseString, ErrorResponse.class);
    assertThat(postResponse.getErrors(), contains("expiryMonth: Expiry month is required"));
  }

  @Test
  void processPayment_whenExpiryMonthIsInvalid_shouldReturnBadRequest() throws Exception {
    PaymentRequest request = PaymentRequest.builder()
        .cardNumber("1234567890123456")
        .expiryMonth(0) // Invalid month
        .expiryYear(2030)
        .currency("USD")
        .amount(1000)
        .cvv("123")
        .build();

    MvcResult postResult = mockMvc.perform(post("/payment")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(PaymentStatus.REJECTED.getName()))
        .andReturn();

    String responseString = postResult.getResponse().getContentAsString();
    ErrorResponse postResponse = objectMapper.readValue(responseString, ErrorResponse.class);
    assertThat(postResponse.getErrors(),
        contains("expiryMonth: Expiry month must be between 1 and 12"));
  }

  @Test
  void processPayment_whenExpiryYearIsMissing_shouldReturnBadRequest() throws Exception {
    PaymentRequest request = PaymentRequest.builder()
        .cardNumber("1234567890123456")
        .expiryMonth(12)
        .currency("USD")
        .amount(1000)
        .cvv("123")
        .build();

    MvcResult postResult = mockMvc.perform(post("/payment")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(PaymentStatus.REJECTED.getName()))
        .andReturn();

    String responseString = postResult.getResponse().getContentAsString();
    ErrorResponse postResponse = objectMapper.readValue(responseString, ErrorResponse.class);
    assertThat(postResponse.getErrors(), contains("expiryYear: Expiry year is required"));
  }

  @Test
  void processPayment_whenExpiryDateIsInThePast_shouldReturnBadRequest() throws Exception {
    PaymentRequest request = PaymentRequest.builder()
        .cardNumber("1234567890123456")
        .expiryMonth(YearMonth.now().getMonthValue())
        .expiryYear(YearMonth.now().getYear() - 1) // Past year
        .currency("USD")
        .amount(1000)
        .cvv("123")
        .build();

    MvcResult postResult = mockMvc.perform(post("/payment")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(PaymentStatus.REJECTED.getName()))
        .andReturn();

    String responseString = postResult.getResponse().getContentAsString();
    ErrorResponse postResponse = objectMapper.readValue(responseString, ErrorResponse.class);
    assertThat(postResponse.getErrors(), contains("Expiry date must be in the future"));
  }

  @Test
  void processPayment_whenCurrencyIsMissing_shouldReturnBadRequest() throws Exception {
    PaymentRequest request = PaymentRequest.builder()
        .cardNumber("1234567890123456")
        .expiryMonth(12)
        .expiryYear(2030)
        .amount(1000)
        .cvv("123")
        .build();

    MvcResult postResult = mockMvc.perform(post("/payment")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(PaymentStatus.REJECTED.getName()))
        .andReturn();

    String responseString = postResult.getResponse().getContentAsString();
    ErrorResponse postResponse = objectMapper.readValue(responseString, ErrorResponse.class);
    assertThat(postResponse.getErrors(), contains("currency: Currency is required"));
  }

  @Test
  void processPayment_whenCurrencyIsInvalid_shouldReturnBadRequest() throws Exception {
    PaymentRequest request = PaymentRequest.builder()
        .cardNumber("1234567890123456")
        .expiryMonth(12)
        .expiryYear(2030)
        .currency("XYZ") // Invalid currency
        .amount(1000)
        .cvv("123")
        .build();

    MvcResult postResult = mockMvc.perform(post("/payment")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(PaymentStatus.REJECTED.getName()))
        .andReturn();

    String responseString = postResult.getResponse().getContentAsString();
    ErrorResponse postResponse = objectMapper.readValue(responseString, ErrorResponse.class);
    assertThat(postResponse.getErrors(),
        contains("currency: Invalid currency code. Must be one of USD, EUR, GBP."));
  }

  @Test
  void processPayment_whenCurrencyLengthIsInvalid_shouldReturnBadRequest() throws Exception {
    PaymentRequest request = PaymentRequest.builder()
        .cardNumber("1234567890123456")
        .expiryMonth(12)
        .expiryYear(2030)
        .currency("US") // Too short
        .amount(1000)
        .cvv("123")
        .build();

    MvcResult postResult = mockMvc.perform(post("/payment")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(PaymentStatus.REJECTED.getName()))
        .andReturn();

    String responseString = postResult.getResponse().getContentAsString();
    ErrorResponse postResponse = objectMapper.readValue(responseString, ErrorResponse.class);
    assertThat(postResponse.getErrors().toString(),
        postResponse.getErrors().contains("currency: Currency must be 3 characters"));
  }

  @Test
  void processPayment_whenAmountIsMissing_shouldReturnBadRequest() throws Exception {
    PaymentRequest request = PaymentRequest.builder()
        .cardNumber("1234567890123456")
        .expiryMonth(12)
        .expiryYear(2030)
        .currency("USD")
        .cvv("123")
        .build();

    MvcResult postResult = mockMvc.perform(post("/payment")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(PaymentStatus.REJECTED.getName()))
        .andReturn();

    String responseString = postResult.getResponse().getContentAsString();
    ErrorResponse postResponse = objectMapper.readValue(responseString, ErrorResponse.class);
    assertThat(postResponse.getErrors(), contains("amount: Amount is required"));
  }

  @Test
  void processPayment_whenCvvIsMissing_shouldReturnBadRequest() throws Exception {
    PaymentRequest request = PaymentRequest.builder()
        .cardNumber("1234567890123456")
        .expiryMonth(12)
        .expiryYear(2030)
        .currency("USD")
        .amount(1000)
        .build();

    MvcResult postResult = mockMvc.perform(post("/payment")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(PaymentStatus.REJECTED.getName()))
        .andReturn();

    String responseString = postResult.getResponse().getContentAsString();
    ErrorResponse postResponse = objectMapper.readValue(responseString, ErrorResponse.class);
    assertThat(postResponse.getErrors(), contains("cvv: CVV is required"));
  }

  @Test
  void processPayment_whenCvvIsTooShort_shouldReturnBadRequest() throws Exception {
    PaymentRequest request = PaymentRequest.builder()
        .cardNumber("1234567890123456")
        .expiryMonth(12)
        .expiryYear(2030)
        .currency("USD")
        .amount(1000)
        .cvv("12") // Too short
        .build();

    MvcResult postResult = mockMvc.perform(post("/payment")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(PaymentStatus.REJECTED.getName()))
        .andReturn();

    String responseString = postResult.getResponse().getContentAsString();
    ErrorResponse postResponse = objectMapper.readValue(responseString, ErrorResponse.class);
    assertThat(postResponse.getErrors(), contains("cvv: CVV must be 3-4 characters long"));
  }

  @Test
  void processPayment_whenCvvContainsNonNumeric_shouldReturnBadRequest() throws Exception {
    PaymentRequest request = PaymentRequest.builder()
        .cardNumber("1234567890123456")
        .expiryMonth(12)
        .expiryYear(2030)
        .currency("USD")
        .amount(1000)
        .cvv("12A")
        .build();

    MvcResult postResult = mockMvc.perform(post("/payment")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(PaymentStatus.REJECTED.getName()))
        .andReturn();

    String responseString = postResult.getResponse().getContentAsString();
    ErrorResponse postResponse = objectMapper.readValue(responseString, ErrorResponse.class);
    assertThat(postResponse.getErrors(), contains("cvv: CVV must only contain numeric characters"));
  }
}
