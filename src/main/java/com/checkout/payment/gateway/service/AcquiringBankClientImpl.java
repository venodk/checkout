package com.checkout.payment.gateway.service;

import com.checkout.payment.gateway.model.AcquiringBankRequest;
import com.checkout.payment.gateway.model.AcquiringBankResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Service
public class AcquiringBankClientImpl implements AcquiringBankClient {

  private static final Logger LOG = LoggerFactory.getLogger(AcquiringBankClientImpl.class);
  private final RestTemplate bankClient;
  private final String url;

  AcquiringBankClientImpl(RestTemplate template, @Value("${bank.payment.url}") String url) {
    this.bankClient = template;
    this.url = url;
  }

  @Override
  public AcquiringBankResponse processPayment(AcquiringBankRequest request) {
    ResponseEntity<AcquiringBankResponse> bankResponse = null;
    try {
      bankResponse = bankClient.postForEntity(url, request, AcquiringBankResponse.class);
    } catch (Exception ex) {
      LOG.error("Bank call failed with error: {}", ex.getMessage());
    }
    if (bankResponse == null ||
        bankResponse.getBody() == null ||
        !bankResponse.getStatusCode().is2xxSuccessful()) {
      return AcquiringBankResponse.builder()
          .authorized(false)
          .authorizationCode(null)
          .build();
    }
    return bankResponse.getBody();
  }
}