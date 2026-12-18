package com.example.paylink.AccountsAndWallet.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.example.paylink.AccountsAndWallet.dto.ApiErrorResponse;
import java.lang.reflect.Method;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

class AccountsExceptionHandlerTest {

    private AccountsExceptionHandler handler;
    private MockHttpServletRequest request;

    @BeforeEach
    void setUp() {
        handler = new AccountsExceptionHandler();
        request = new MockHttpServletRequest("GET", "/api/wallets/test");
    }

    @Test
    void shouldReturn405ForMethodNotSupported() {
        HttpRequestMethodNotSupportedException ex =
                new HttpRequestMethodNotSupportedException("DELETE", List.of("GET"));

        ResponseEntity<ApiErrorResponse> response =
                handler.handleMethodNotSupported(ex, request);

        assertEquals(HttpStatus.METHOD_NOT_ALLOWED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(405, response.getBody().status());
        assertEquals(
                "HTTP method 'DELETE' is not supported for this endpoint",
                response.getBody().message());
    }

    @Test
    void shouldReturn415ForMediaTypeNotSupported() {
        HttpMediaTypeNotSupportedException ex = new HttpMediaTypeNotSupportedException(
                MediaType.TEXT_PLAIN, List.of(MediaType.APPLICATION_JSON));

        ResponseEntity<ApiErrorResponse> response =
                handler.handleMediaTypeNotSupported(ex, request);

        assertEquals(HttpStatus.UNSUPPORTED_MEDIA_TYPE, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(415, response.getBody().status());
        assertEquals("Unsupported media type", response.getBody().message());
    }

    @Test
    void shouldReturnSanitized400ForMethodArgumentTypeMismatch() throws Exception {
        Method sampleMethod = SampleTarget.class.getDeclaredMethod("acceptInteger", Integer.class);
        MethodParameter parameter = new MethodParameter(sampleMethod, 0);
        MethodArgumentTypeMismatchException ex = new MethodArgumentTypeMismatchException(
                "bad-value",
                Integer.class,
                "count",
                parameter,
                new NumberFormatException("For input string: \"bad-value\""));

        ResponseEntity<ApiErrorResponse> response = handler.handleTypeMismatch(ex, request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(400, response.getBody().status());
        assertEquals("Invalid value for parameter 'count'", response.getBody().message());
        assertFalse(response.getBody().message().contains("java.lang.Integer"));
        assertFalse(response.getBody().message().contains("NumberFormatException"));
    }

    @Test
    void shouldReturnSanitized400ForMissingRequestHeader() throws Exception {
        Method sampleMethod = SampleTarget.class.getDeclaredMethod("acceptHeader", String.class);
        MethodParameter parameter = new MethodParameter(sampleMethod, 0);
        MissingRequestHeaderException ex =
                new MissingRequestHeaderException("X-Customer-Id", parameter);

        ResponseEntity<ApiErrorResponse> response =
                handler.handleServletRequestBinding(ex, request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(400, response.getBody().status());
        assertEquals(
                "Invalid or missing request parameters or headers",
                response.getBody().message());
    }

    @Test
    void shouldPreserve404ForServletErrorResponseException() {
        NoResourceFoundException ex =
                new NoResourceFoundException(HttpMethod.GET, "/api/wallets/unknown", "");

        ResponseEntity<ApiErrorResponse> response =
                handler.handleServletException(ex, request);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(404, response.getBody().status());
    }

    @Test
    void shouldReturnSanitized400ForMalformedJson() {
        HttpInputMessage inputMessage = new MockHttpInputMessage(new byte[0]);
        HttpMessageNotReadableException ex = new HttpMessageNotReadableException(
                "Jackson failed at line 1, com.example.paylink.Dto", inputMessage);

        ResponseEntity<ApiErrorResponse> response = handler.handleMalformedJson(ex, request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(400, response.getBody().status());
        assertEquals("Malformed or unreadable JSON request body", response.getBody().message());
        assertFalse(response.getBody().message().contains("Jackson"));
    }

    @Test
    void shouldReturnSanitized500ForUnexpectedIllegalStateException() {
        IllegalStateException ex = new IllegalStateException(
                "SELECT * FROM wallets failed on jdbc:sqlserver://db:1433");

        ResponseEntity<ApiErrorResponse> response =
                handler.handleUnexpectedException(ex, request);

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(500, response.getBody().status());
        assertEquals("An unexpected internal error occurred", response.getBody().message());
        assertFalse(response.getBody().message().contains("SELECT"));
        assertFalse(response.getBody().message().contains("jdbc:"));
    }

    @Test
    void shouldPreserveExistingCustomExceptionMappings() {
        ResponseEntity<ApiErrorResponse> badRequest = handler.handleInvalidLedgerOperation(
                new InvalidLedgerOperationException("Invalid ledger input"), request);
        assertEquals(HttpStatus.BAD_REQUEST, badRequest.getStatusCode());
        assertEquals(400, badRequest.getBody().status());

        ResponseEntity<ApiErrorResponse> paymentRequired = handler.handleCardDeclined(
                new CardPaymentDeclinedException("Card declined"), request);
        assertEquals(HttpStatus.PAYMENT_REQUIRED, paymentRequired.getStatusCode());
        assertEquals(402, paymentRequired.getBody().status());

        ResponseEntity<ApiErrorResponse> forbidden = handler.handleUnauthorized(
                new UnauthorizedWalletAccessException("Access denied"), request);
        assertEquals(HttpStatus.FORBIDDEN, forbidden.getStatusCode());
        assertEquals(403, forbidden.getBody().status());

        ResponseEntity<ApiErrorResponse> notFound = handler.handleNotFound(
                new AccountNotFoundException("Wallet not found"), request);
        assertEquals(HttpStatus.NOT_FOUND, notFound.getStatusCode());
        assertEquals(404, notFound.getBody().status());

        ResponseEntity<ApiErrorResponse> conflict = handler.handleConflict(
                new InsufficientBalanceException("Insufficient balance"), request);
        assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());
        assertEquals(409, conflict.getBody().status());
    }

    private static class SampleTarget {

        @SuppressWarnings("unused")
        void acceptInteger(Integer count) {
        }

        @SuppressWarnings("unused")
        void acceptHeader(String customerId) {
        }
    }
}
