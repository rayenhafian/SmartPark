package com.smartpark.payment.security;

import com.smartpark.payment.PaymentProperties;
import com.smartpark.payment.exception.InvalidSignatureException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Vérifie la signature HMAC-SHA256 du webhook : en-tête X-Signature = hex(HMAC(secret, corps brut)).
 * Le préfixe "sha256=" est accepté. Le secret vient d'une variable d'environnement (PAYMENT_WEBHOOK_SECRET).
 */
@Component
public class WebhookSignatureVerifier {

    private final String secret;

    public WebhookSignatureVerifier(PaymentProperties props) {
        this.secret = props.webhook().secret();
    }

    public void verify(String rawBody, String signatureHeader) {
        if (signatureHeader == null || signatureHeader.isBlank() || rawBody == null) {
            throw new InvalidSignatureException("Signature du webhook absente");
        }
        String received = signatureHeader.trim();
        if (received.startsWith("sha256=")) {
            received = received.substring("sha256=".length());
        }
        byte[] expected = sign(secret, rawBody).getBytes(StandardCharsets.UTF_8);
        // Comparaison en temps constant
        if (!MessageDigest.isEqual(expected, received.toLowerCase().getBytes(StandardCharsets.UTF_8))) {
            throw new InvalidSignatureException("Signature du webhook invalide");
        }
    }

    public static String sign(String secret, String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC indisponible", e);
        }
    }
}
