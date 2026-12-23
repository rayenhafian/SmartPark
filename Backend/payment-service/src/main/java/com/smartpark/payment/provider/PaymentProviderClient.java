package com.smartpark.payment.provider;

import java.math.BigDecimal;

/** Échanges HTTPS avec le fournisseur de paiement externe (sandbox). */
public interface PaymentProviderClient {

    /** Demande d'initiation : le fournisseur retourne sa référence et l'URL de paiement. */
    ProviderInitResult initiate(String paymentRef, BigDecimal amount, String currency);

    /** Interrogation du statut (utilisée quand le webhook n'arrive pas). */
    ProviderStatusResult fetchStatus(String providerReference);

    /** Demande de remboursement. */
    ProviderRefundResult refund(String providerReference, String refundRef, BigDecimal amount);

    record ProviderInitResult(String providerReference, String checkoutUrl) {}

    /** status : PENDING, SUCCEEDED ou FAILED. */
    record ProviderStatusResult(String providerReference, String status, BigDecimal amount, String currency,
                                String resultCode) {}

    record ProviderRefundResult(String providerRefundId, String status) {}
}
