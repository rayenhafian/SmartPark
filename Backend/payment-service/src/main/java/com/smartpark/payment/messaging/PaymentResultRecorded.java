package com.smartpark.payment.messaging;

/** Événement Spring interne : un résultat de paiement vient d'être enregistré en base. */
public record PaymentResultRecorded(Long paymentId) {
}
