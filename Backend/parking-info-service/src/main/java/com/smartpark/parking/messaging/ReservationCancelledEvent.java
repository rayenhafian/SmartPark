package com.smartpark.parking.messaging;

/** Message de MS4 : seuls les champs utiles à MS3 sont lus. */
public record ReservationCancelledEvent(String eventId, String eventType, String reservationRef) {
}
