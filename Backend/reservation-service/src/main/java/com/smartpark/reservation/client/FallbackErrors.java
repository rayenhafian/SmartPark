package com.smartpark.reservation.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartpark.reservation.exception.DependencyUnavailableException;
import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Outils communs aux fallbacks : statut HTTP, message d'erreur JSON commun, erreur 503. */
final class FallbackErrors {

    private static final Logger log = LoggerFactory.getLogger(FallbackErrors.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private FallbackErrors() {}

    /** Statut HTTP reçu, ou -1 (délai dépassé, connexion refusée, circuit ouvert). */
    static int status(Throwable cause) {
        return cause instanceof FeignException e ? e.status() : -1;
    }

    static String message(Throwable cause, String defaultMessage) {
        try {
            String message = MAPPER.readTree(((FeignException) cause).contentUTF8()).path("message").asText();
            return message.isBlank() ? defaultMessage : message;
        } catch (Exception e) {
            return defaultMessage;
        }
    }

    static DependencyUnavailableException unavailable(String service, Throwable cause) {
        log.warn("{} en échec : {}", service, cause.toString());
        return new DependencyUnavailableException(service + " temporairement indisponible");
    }
}
