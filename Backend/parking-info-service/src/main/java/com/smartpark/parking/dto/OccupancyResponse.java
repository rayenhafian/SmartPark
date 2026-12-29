package com.smartpark.parking.dto;

/** Accusé de réception du capteur. */
public record OccupancyResponse(String eventId, Result result, long availableSpots) {

    /** DUPLICATE : eventId déjà reçu. IGNORED : mesure trop ancienne ou place hors service. */
    public enum Result { APPLIED, DUPLICATE, IGNORED }
}
