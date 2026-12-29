package com.smartpark.payment.provider;

import com.smartpark.payment.PaymentProperties;
import com.smartpark.payment.exception.ProviderUnavailableException;
import java.math.BigDecimal;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Client REST du fournisseur. Délais (doc 5.5.4) : connexion 3 s, réponse 10 s, aucune nouvelle tentative
 * automatique. Toute erreur réseau, délai dépassé ou réponse en erreur devient ProviderUnavailableException.
 */
@Component
public class HttpPaymentProviderClient implements PaymentProviderClient {

    private static final Logger log = LoggerFactory.getLogger(HttpPaymentProviderClient.class);

    private final RestClient client;

    public HttpPaymentProviderClient(PaymentProperties props) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(props.provider().connectTimeout());
        factory.setReadTimeout(props.provider().readTimeout());
        this.client = RestClient.builder()
                .baseUrl(props.provider().baseUrl())
                .requestFactory(factory)
                .build();
    }

    @Override
    public ProviderInitResult initiate(String paymentRef, BigDecimal amount, String currency) {
        try {
            ProviderInitResult r = client.post().uri("/transactions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("merchantReference", paymentRef, "amount", amount, "currency", currency))
                    .retrieve()
                    .body(ProviderInitResult.class);
            if (r == null || r.providerReference() == null) {
                throw new ProviderUnavailableException("Réponse du fournisseur invalide");
            }
            return r;
        } catch (RestClientException e) {
            log.warn("Initiation refusée ou fournisseur injoignable pour {} : {}", paymentRef, e.getMessage());
            throw new ProviderUnavailableException("Service de paiement temporairement indisponible");
        }
    }

    @Override
    public ProviderStatusResult fetchStatus(String providerReference) {
        try {
            return client.get().uri("/transactions/{ref}", providerReference)
                    .retrieve()
                    .body(ProviderStatusResult.class);
        } catch (RestClientException e) {
            throw new ProviderUnavailableException("Fournisseur injoignable : " + e.getMessage());
        }
    }

    @Override
    public ProviderRefundResult refund(String providerReference, String refundRef, BigDecimal amount) {
        try {
            return client.post().uri("/transactions/{ref}/refunds", providerReference)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("refundReference", refundRef, "amount", amount))
                    .retrieve()
                    .body(ProviderRefundResult.class);
        } catch (RestClientException e) {
            throw new ProviderUnavailableException("Remboursement refusé ou fournisseur injoignable : " + e.getMessage());
        }
    }
}
