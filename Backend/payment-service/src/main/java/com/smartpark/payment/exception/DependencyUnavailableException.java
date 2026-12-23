package com.smartpark.payment.exception;

/** Un autre microservice appelé en synchrone (ex. user-service) est injoignable : 503. */
public class DependencyUnavailableException extends RuntimeException {

    public DependencyUnavailableException(String message) {
        super(message);
    }
}
