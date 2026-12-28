package com.smartpark.reservation.exception;

/** MS1 refuse le conducteur : inexistant, invalide ou désactivé (403). */
public class DriverRejectedException extends RuntimeException {
    public DriverRejectedException(String message) { super(message); }
}
