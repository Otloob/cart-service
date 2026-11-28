package com.otloob.cart.adapter.in.web;

import com.otloob.cart.domain.CartException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.net.URI;
import java.util.List;
import java.util.Map;

/**
 * Turns every error into RFC 7807 Problem Details (application/problem+json) with a stable "code":
 * {"type": ".../errors/cart-restaurant-conflict", "title": "Conflict", "status": 409,
 *  "code": "CART_RESTAURANT_CONFLICT", "detail": "...", "instance": "/api/v1/carts/current/items"}
 */
@RestControllerAdvice
class ProblemHandler extends ResponseEntityExceptionHandler {

    private static final String DOCS = "https://docs.otloob.com/errors/";

    @ExceptionHandler(CartException.class)
    ProblemDetail handleCart(CartException ex, HttpServletRequest request) {
        HttpStatus status = switch (ex.kind()) {
            case UNAUTHENTICATED -> HttpStatus.UNAUTHORIZED;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CONFLICT -> HttpStatus.CONFLICT;
            case RULE_BROKEN -> HttpStatus.UNPROCESSABLE_CONTENT;
            case UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
        };
        ProblemDetail problem = problem(status, ex.code(), ex.getMessage(), request.getRequestURI());
        if (ex.reason() != null) problem.setProperty("reason", ex.reason());
        return problem;
    }

    /** @Valid failed -> 400 with the list of bad fields. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex, HttpHeaders headers,
                                                                  HttpStatusCode status, WebRequest request) {
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request has invalid fields", path(request));
        List<Map<String, String>> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> Map.of("field", e.getField(), "message", String.valueOf(e.getDefaultMessage())))
                .toList();
        problem.setProperty("errors", errors);
        return handleExceptionInternal(ex, problem, headers, HttpStatus.BAD_REQUEST, request);
    }

    /** Missing X-User-Id -> 401 (step 8 replaces this with JWT). */
    @Override
    protected ResponseEntity<Object> handleServletRequestBindingException(ServletRequestBindingException ex, HttpHeaders headers,
                                                                          HttpStatusCode status, WebRequest request) {
        if (ex instanceof MissingRequestHeaderException missing && CartController.USER_HEADER.equals(missing.getHeaderName())) {
            ProblemDetail problem = problem(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Missing user identity", path(request));
            return handleExceptionInternal(ex, problem, headers, HttpStatus.UNAUTHORIZED, request);
        }
        return super.handleServletRequestBindingException(ex, headers, status, request);
    }

    private static ProblemDetail problem(HttpStatus status, String code, String detail, String path) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create(DOCS + code.toLowerCase().replace('_', '-')));
        problem.setInstance(URI.create(path));
        problem.setProperty("code", code);
        return problem;
    }

    private static String path(WebRequest request) {
        return ((ServletWebRequest) request).getRequest().getRequestURI();
    }
}
