# Payment Gateway

This is the Java version of the Payment Gateway challenge.

## Requirements
- JDK 17
- Docker

## Template structure

src/ - A skeleton SpringBoot Application

test/ - Some simple JUnit tests

imposters/ - contains the bank simulator configuration. Don't change this

docker-compose.yml - configures the bank simulator


## API
- `POST /payment` - process a payment
- `GET /payment/{id}` - retrieve a payment by payment id
- `Swagger UI` - http://localhost:8090/swagger-ui/index.html

## Design Decisions
- **Separation of Concerns**: The application follows a standard layered architecture (Controller, Service, Repository) to ensure separation of concerns and testability.
- **Data Transfer Objects (DTOs)**: Explicit request and response models (`PaymentRequest`, `PaymentResponse`) are used to decouple the API contract from internal domain models (`PaymentDetails`).
- **Validation**: Bean Validation annotations are used extensively on the `PaymentRequest` object to ensure data integrity at the edge of the application. Custom validators were created for currency codes and future expiry dates.
- **Error Handling**: A global `@ControllerAdvice` (`CommonExceptionHandler`) is implemented to provide consistent and structured error responses, particularly for validation failures (mapping to `REJECTED` status).
- **Error List**: Multiple validation errors messages are included for a single request.
- **Repository Interface**: A `PaymentRepository` interface is defined to abstract the data storage mechanism, currently backed by a simple `ConcurrentHashMap` for the test double requirement.
- **Currency Support**: The system is currently configured to support only (USD, EUR, GBP).

## Assumptions
- **Idempotency**: The current implementation does not handle idempotency for payment processing.
- **Security**: No authentication or authorization mechanisms are implemented on the API endpoints.
- **Bank Simulator Availability**: The application assumes the acquiring bank simulator is running and accessible at the configured URL when processing a payment.
- **Bank Error Handling**: Any non-2xx HTTP status code from the acquiring bank is treated as a declined payment.
- **Currency**: Negative values are allowed since the requirement is not specified the case.

## Notes
- **Testing**: The application includes integration tests using Spring Boot Test's `MockMvc`.
- **Card Number Masking**: The API strictly adheres to the requirement of only returning the last four digits of the card number in responses for compliance reasons.