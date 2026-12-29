package com.smartpark.payment.security;

import static org.junit.jupiter.api.Assertions.*;

import com.smartpark.payment.PaymentProperties;
import com.smartpark.payment.exception.InvalidSignatureException;
import org.junit.jupiter.api.Test;

class WebhookSignatureVerifierTest {

    private final WebhookSignatureVerifier verifier = new WebhookSignatureVerifier(
            new PaymentProperties(null, new PaymentProperties.Webhook("s3cret", "X-Signature"), null, null));

    private static final String BODY = "{\"eventId\":\"whk-1\",\"amount\":9.0}";

    @Test
    void validSignatureIsAccepted() {
        assertDoesNotThrow(() -> verifier.verify(BODY, WebhookSignatureVerifier.sign("s3cret", BODY)));
        assertDoesNotThrow(() -> verifier.verify(BODY, "sha256=" + WebhookSignatureVerifier.sign("s3cret", BODY)));
    }

    @Test
    void wrongSecretIsRejected() {
        assertThrows(InvalidSignatureException.class,
                () -> verifier.verify(BODY, WebhookSignatureVerifier.sign("other", BODY)));
    }

    @Test
    void tamperedBodyIsRejected() {
        String sig = WebhookSignatureVerifier.sign("s3cret", BODY);
        assertThrows(InvalidSignatureException.class, () -> verifier.verify(BODY.replace("9.0", "0.1"), sig));
    }

    @Test
    void missingSignatureIsRejected() {
        assertThrows(InvalidSignatureException.class, () -> verifier.verify(BODY, null));
    }
}
