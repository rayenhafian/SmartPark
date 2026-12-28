package com.smartpark.reservation.entity;

import java.util.Set;

/** Statuts et transitions autorisées (doc 5.4.2). */
public enum ReservationStatus {
    PENDING_PAYMENT, CONFIRMED, PAYMENT_FAILED, EXPIRED, CANCELLED, COMPLETED;

    public boolean canMoveTo(ReservationStatus next) {
        return switch (this) {
            case PENDING_PAYMENT -> Set.of(CONFIRMED, PAYMENT_FAILED, EXPIRED, CANCELLED).contains(next);
            case CONFIRMED -> Set.of(CANCELLED, COMPLETED).contains(next);
            default -> false;
        };
    }
}
