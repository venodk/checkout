package com.checkout.payment.gateway.controller;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.model.AcquiringBankResponse;
import com.checkout.payment.gateway.model.ErrorResponse;
import com.checkout.payment.gateway.model.PaymentDetails;
import com.checkout.payment.gateway.model.PaymentRequest;
import com.checkout.payment.gateway.model.PaymentResponse;
import com.checkout.payment.gateway.repository.PaymentRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.YearMonth;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@SpringBootTest
@AutoConfigureMockMvc
class PaymentGatewayControllerTest {

  @Autowired
  private MockMvc mockMvc;
  @Autowired
  private ObjectMapper objectMapper;
  @MockBean
  private PaymentRepository paymentRepository; // Mock the repository for isolation in some tests

  // Mock WebClient and its fluent API for AcquiringBankClientImpl
  @MockBean
  private WebClient webClient;
  @Mock
  private WebClient.RequestBodyUriSpec requestBodyUriSpec;
  @Mock
  private WebClient.RequestBodySpec requestBodySpec;
  @Mock
  private WebClient.RequestHeadersSpec requestHeadersSpec;
  @Mock
  private WebClient.ResponseSpec responseSpec;


  @BeforeEach
  void setUp() {
    // Reset mocks and common WebClient fluent API chain setup
    // This setup is for the AcquiringBankClientImpl to use the mocked WebClient
    when(webClient.post()).thenReturn(requestBodyUriSpec);
    when(requestBodyUriSpec.uri(anyString())).thenReturn(requestBodySpec);
    when(requestBodySpec.bodyValue(any())).thenReturn(requestHeadersSpec);
    when(requestHeadersSpec.retrieve()).thenReturn(responseSpec);

    // Default behavior for onStatus: just return the responseSpec itself
    // This is important because onStatus is called before bodyToMono
    when(responseSpec.onStatus(any(Predicate.class), any(Function.class))).thenReturn(responseSpec);

    // Mock the repository methods to return reactive types
    when(paymentRepository.save(any(PaymentDetails.class))).thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));
    when(paymentRepository.findById(anyString())).thenReturn(Mono.empty()); // Default to empty
  }

  // --- GET /payment/{paymentId} Tests ---

  @Test
  void getPayment_whenPaymentWithIdExist_shouldReturnCorrectPayment() throws Exception {
    // Given
    String paymentId = UUID.randomUUID().toString();
    PaymentDetails paymentDetails = PaymentDetails.builder()
        .id(paymentId)
        .amount(1000)
        .cardNumber("4111111111112345")
        .currency("USD")
        .status(PaymentStatus.AUTHORIZED)
        .expiryMonth(12)
        .expiryYear(2030)
        .cvv("123")
        .build();

    when(paymentRepository.findById(paymentId)).thenReturn(Mono.just(paymentDetails));

    // When & Then
    mockMvc.perform(get("/payment/" + paymentId)
            .accept(MediaType.APPLICATION_JSON)) // Explicitly accept JSON
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(paymentId))
        .andExpect(jsonPath("$.status").value(PaymentStatus.AUTHORIZED.getName()))
        .andExpect(jsonPath("$.lastFourCardDigits").value("2345"))
        .andExpect(jsonPath("$.expiryMonth").value(paymentDetails.getExpiryMonth()))
        .andExpect(jsonPath("$.expiryYear").value(paymentDetails.getExpiryYear()))
        .andExpect(jsonPath("$.currency").value(paymentDetails.getCurrency()))
        .andExpect(jsonPath("$.amount").value(paymentDetails.getAmount()));
  }

  @Test
  void getPayment_whenPaymentWithIdDoesNotExist_shouldReturnNotFound() throws Exception {
    // Given a non-existent ID, paymentRepository.findById will return Mono.empty() by default mock setup
    // The service layer will convert Mono.empty() to Mono.error(EventProcessingException)

    // When & Then
    MvcResult result = mockMvc.perform(get("/payment/" + UUID.randomUUID())
            .accept(MediaType.APPLICATION_JSON))
        .andExpect(status().isNotFound()) // Expect 404
        .andReturn();

    String responseString = result.getResponse().getContentAsString();
    ErrorResponse errorResponse = objectMapper.readValue(responseString, ErrorResponse.class);
    assertEquals("Payment id not found", errorResponse.getMessage());
    assertEquals(errorResponse.getStatus().getName(), PaymentStatus.REJECTED.getName());
  }

  // --- POST /payment Tests (Valid Scenarios) ---

  @Test
  void processPayment_whenValidRequest_shouldReturnOkAndThenRetrievePayment() throws Exception {
    // Given
    PaymentRequest request = PaymentRequest.builder()
        .cardNumber("4111111111112345") // Ends in 5 (odd) for authorized response from mock bank
        .expiryMonth(YearMonth.now().getMonthValue())
        .expiryYear(YearMonth.now().getYear() + 1) // Ensure future date
        .currency("USD")
        .amount(1000)
        .cvv("123")
        .build();

    // Mock WebClient for a successful bank response
    AcquiringBankResponse mockBankResponse = AcquiringBankResponse.builder()
        .authorized(true)
        .authorizationCode(UUID.randomUUID().toString())
        .build();
    when(responseSpec.bodyToMono(AcquiringBankResponse.class)).thenReturn(Mono.just(mockBankResponse));

    // 1. Perform POST request to process payment
    MvcResult postResult = mockMvc.perform(post("/payment")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request))
            .accept(MediaType.APPLICATION_JSON)) // Explicitly accept JSON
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

    // Extract payment ID from the POST response
    String responseString = postResult.getResponse().getContentAsString();
    PaymentResponse postResponse = objectMapper.readValue(responseString, PaymentResponse.class);
    String retrievedPaymentId = postResponse.getId();

    // Mock repository for the GET call
    PaymentDetails retrievedPaymentDetails = PaymentDetails.builder()
        .id(retrievedPaymentId)
        .cardNumber(request.getCardNumber())
        .expiryMonth(request.getExpiryMonth())
        .expiryYear(request.getExpiryYear())
        .currency(request.getCurrency())
        .amount(request.getAmount())
        .cvv(request.getCvv())
        .status(PaymentStatus.AUTHORIZED)
        .build();
    when(paymentRepository.findById(retrievedPaymentId)).thenReturn(Mono.just(retrievedPaymentDetails));


    // 2. Perform GET request to retrieve the payment using the extracted ID
    mockMvc.perform(get("/payment/" + retrievedPaymentId)
            .accept(MediaType.APPLICATION_JSON)) // Explicitly accept JSON
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(retrievedPaymentId))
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
    // Given
    PaymentRequest request = PaymentRequest.builder()
        .cardNumber("4111111111112344") // Ends in 4 (even) for declined response from mock bank
        .expiryMonth(YearMonth.now().getMonthValue())
        .expiryYear(YearMonth.now().getYear() + 1) // Ensure future date
        .currency("EUR")
        .amount(500)
        .cvv("123")
        .build();

    // Mock WebClient for a declined bank response
    AcquiringBankResponse mockBankResponse = AcquiringBankResponse.builder()
        .authorized(false)
        .authorizationCode(null)
        .build();
    when(responseSpec.bodyToMono(AcquiringBankResponse.class)).thenReturn(Mono.just(mockBankResponse));

    // When & Then
    mockMvc.perform(post("/payment")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request))
            .accept(MediaType.APPLICATION_JSON)) // Explicitly accept JSON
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
  void processPayment_whenAcquiringBankReturnsServiceUnavailable_shouldReturnServiceUnavailable()
      throws Exception {
    // Given
    PaymentRequest request = PaymentRequest.builder()
        .cardNumber("4111111111112340") // Ends in 0 for service unavailable from mock bank
        .expiryMonth(YearMonth.now().getMonthValue())
        .expiryYear(YearMonth.now().getYear() + 1) // Ensure future date
        .currency("GBP")
        .amount(2000)
        .cvv("123")
        .build();

    // Mock WebClient to throw AcquiringBankUnavailableException for 503
    when(responseSpec.onStatus(any(Predicate.class), any(Function.class))).thenAnswer(invocation -> {
      Predicate<HttpStatus> statusPredicate = invocation.getArgument(0);
      if (statusPredicate.test(HttpStatus.SERVICE_UNAVAILABLE)) {
        Function<ClientResponse, Mono<? extends Throwable>> exceptionFunction = invocation.getArgument(1);
        ClientResponse mockClientResponse = mock(ClientResponse.class);
        when(mockClientResponse.statusCode()).thenReturn(HttpStatus.SERVICE_UNAVAILABLE);
        return exceptionFunction.apply(mockClientResponse);
      }
      return responseSpec; // Should not be reached in this specific test path
    });
    when(responseSpec.bodyToMono(AcquiringBankResponse.class)).thenReturn(Mono.error(new RuntimeException("Should not be called")));


    // When & Then
    MvcResult result = mockMvc.perform(post("/payment")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request))
            .accept(MediaType.APPLICATION_JSON)) // Explicitly accept JSON
        .andExpect(status().isServiceUnavailable()) // Expect 503
        .andReturn();

    String responseString = result.getResponse().getContentAsString();
    ErrorResponse errorResponse = objectMapper.readValue(responseString, ErrorResponse.class);
    assertEquals("Acquiring bank returned 503", errorResponse.getMessage());
    assertEquals(errorResponse.getStatus().getName(), PaymentStatus.DECLINED.getName()); // Service maps to DECLINED
  }

  // --- POST /payment Tests (Invalid Scenarios - Validation) ---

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
            .content(objectMapper.writeValueAsString(request))
            .accept(MediaType.APPLICATION_JSON))
        .andExpect(status().isBadRequest())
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
            .content(objectMapper.writeValueAsString(request))
            .accept(MediaType.APPLICATION_JSON))
        .andExpect(status().isBadRequest())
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
            .content(objectMapper.writeValueAsString(request))
            .accept(MediaType.APPLICATION_JSON))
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
            .content(objectMapper.writeValueAsString(request))
            .accept(MediaType.APPLICATION_JSON))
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
            .content(objectMapper.writeValueAsString(request))
            .accept(MediaType.APPLICATION_JSON))
        .andExpect(status().isBadRequest())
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
            .content(objectMapper.writeValueAsString(request))
            .accept(MediaType.APPLICATION_JSON))
        .andExpect(status().isBadRequest())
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
            .content(objectMapper.writeValueAsString(request))
            .accept(MediaType.APPLICATION_JSON))
        .andExpect(status().isBadRequest())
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
            .content(objectMapper.writeValueAsString(request))
            .accept(MediaType.APPLICATION_JSON))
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
            .content(objectMapper.writeValueAsString(request))
            .accept(MediaType.APPLICATION_JSON))
        .andExpect(status().isBadRequest())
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
            .content(objectMapper.writeValueAsString(request))
            .accept(MediaType.APPLICATION_JSON))
        .andExpect(status().isBadRequest())
        .andReturn();

    String responseString = postResult.getResponse().getContentAsString();
    ErrorResponse postResponse = objectMapper.readValue(responseString, ErrorResponse.class);
    assertThat(postResponse.getErrors(),
        contains("currency: Currency must be 3 characters"));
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
            .content(objectMapper.writeValueAsString(request))
            .accept(MediaType.APPLICATION_JSON))
        .andExpect(status().isBadRequest())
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
            .content(objectMapper.writeValueAsString(request))
            .accept(MediaType.APPLICATION_JSON))
        .andExpect(status().isBadRequest())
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
            .content(objectMapper.writeValueAsString(request))
            .accept(MediaType.APPLICATION_JSON))
        .andExpect(status().isBadRequest())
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
            .content(objectMapper.writeValueAsString(request))
            .accept(MediaType.APPLICATION_JSON))
        .andExpect(status().isBadRequest())
        .andReturn();

    String responseString = postResult.getResponse().getContentAsString();
    ErrorResponse postResponse = objectMapper.readValue(responseString, ErrorResponse.class);
    assertThat(postResponse.getErrors(), contains("cvv: CVV must only contain numeric characters"));
  }
}