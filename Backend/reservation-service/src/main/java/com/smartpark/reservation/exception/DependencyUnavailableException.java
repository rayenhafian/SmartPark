package com.smartpark.reservation.exception;

/** MS1, MS3 ou MS5 injoignable ou en erreur (503). */
public class DependencyUnavailableException extends RuntimeException {
    public DependencyUnavailableException(String message) { super(message); }
}
