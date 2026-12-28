package com.smartpark.reservation.exception;

public class ConflictException extends RuntimeException {
    public ConflictException(String message) { super(message); }
}
