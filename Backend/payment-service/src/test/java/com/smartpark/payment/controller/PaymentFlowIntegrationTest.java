package com.smartpark.payment.controller;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartpark.payment.client.UserServiceClient;
import com.smartpark.payment.client.UserServiceClient.DriverValidation;
import com.smartpark.payment.entity.PaymentStatus;
import com.smartpark.payment.exception.ProviderUnavailableException;
import com.smartpark.payment.provider.PaymentProviderClient;
import com.smartpark.payment.provider.PaymentProviderClient.ProviderInitResult;
import com.smartpark.payment.provider.PaymentProviderClient.ProviderRefundResult;
import com.smartpark.payment.repository.PaymentRepository;
import com.smartpark.payment.security.WebhookSignatureVerifier;
import feign.FeignException;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Parcours complet de MS5 sur H2 : initiation, webhook signé, facture, remboursement.
 * Le fournisseur et RabbitMQ sont simulés (mocks).
 */
@SpringBootTest
@AutoConfigureMockMvc
class PaymentFlowIntegrationTest {

    private static final String SECRET = "test-secret";
    private static final String DRIVER = "driver-1";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired PaymentRepository payments;

    @MockBean PaymentProviderClient provider;
    @MockBean RabbitTemplate rabbit;
    @MockBean JwtDecoder jwtDecoder;
    @MockBean UserServiceClient users;

    @BeforeEach
    void providerAcceptsInitiation() {
        when(provider.initiate(anyString(), any(), anyString())).thenAnswer(inv ->
                new ProviderInitResult("tx_" + UUID.randomUUID().toString().substring(0, 8),
                        "https://sandbox.test/checkout"));
        when(provider.refund(anyString(), anyString(), any())).thenReturn(new ProviderRefundResult("re_1", "SUCCEEDED"));
        when(users.validateDriver(anyString())).thenAnswer(inv ->
                new DriverValidation(12L, inv.getArgument(0), true, true));
    }

    private static JwtRequestPostProcessor driver(String sub) {
        return jwt().jwt(j -> j.subject(sub));
    }

    private static JwtRequestPostProcessor admin() {
        return jwt().jwt(j -> j.subject("admin-1")).authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    private String initBody(String reservationRef, String amount) {
        return """
               {"reservationRef":"%s","driverKeycloakId":"%s","amount":%s,"currency":"TND"}
               """.formatted(reservationRef, DRIVER, amount);
    }

    private JsonNode initiate(String reservationRef) throws Exception {
        String json = mvc.perform(post("/api/payments").with(driver(DRIVER))
                        .contentType(MediaType.APPLICATION_JSON).content(initBody(reservationRef, "9.0")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.checkoutUrl").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(json);
    }

    private String providerRef(String paymentRef) throws Exception {
        String json = mvc.perform(get("/api/payments/" + paymentRef).with(driver(DRIVER)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(json).get("providerReference").asText();
    }

    private org.springframework.test.web.servlet.ResultActions webhook(String eventId, String providerRef,
                                                                       String status, String amount) throws Exception {
        String body = """
                      {"eventId":"%s","providerReference":"%s","status":"%s","amount":%s,"currency":"TND"}"""
                .formatted(eventId, providerRef, status, amount);
        return mvc.perform(post("/api/payments/webhook").contentType(MediaType.APPLICATION_JSON)
                .header("X-Signature", WebhookSignatureVerifier.sign(SECRET, body)).content(body));
    }

    private static String newId() {
        return UUID.randomUUID().toString();
    }

    @Test
    void initiationIsIdempotentOnReservationRef() throws Exception {
        String res = newId();
        String paymentRef = initiate(res).get("paymentRef").asText();

        mvc.perform(post("/api/payments").with(driver(DRIVER))
                        .contentType(MediaType.APPLICATION_JSON).content(initBody(res, "9.0")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentRef").value(paymentRef));
        verify(provider, times(1)).initiate(eq(paymentRef), any(), anyString());
    }

    @Test
    void invalidInitiationReturns400() throws Exception {
        mvc.perform(post("/api/payments").with(driver(DRIVER))
                        .contentType(MediaType.APPLICATION_JSON).content(initBody(newId(), "-5")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void driverCannotPayForAnotherDriver() throws Exception {
        mvc.perform(post("/api/payments").with(driver("someone-else"))
                        .contentType(MediaType.APPLICATION_JSON).content(initBody(newId(), "9.0")))
                .andExpect(status().isForbidden());
    }

    @Test
    void unauthenticatedCallIsRejected() throws Exception {
        mvc.perform(get("/api/payments/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void providerDownGives503AndFailedPayment() throws Exception {
        when(provider.initiate(anyString(), any(), anyString()))
                .thenThrow(new ProviderUnavailableException("down"));
        String res = newId();

        mvc.perform(post("/api/payments").with(driver(DRIVER))
                        .contentType(MediaType.APPLICATION_JSON).content(initBody(res, "9.0")))
                .andExpect(status().isServiceUnavailable());

        var p = payments.findByReservationRef(res).orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals(PaymentStatus.FAILED, p.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals("PROVIDER_UNAVAILABLE", p.getFailureReason());
    }

    @Test
    void successfulWebhookConfirmsPaymentIssuesInvoiceAndPublishesEvent() throws Exception {
        String paymentRef = initiate(newId()).get("paymentRef").asText();
        String tx = providerRef(paymentRef);

        mvc.perform(get("/api/payments/" + paymentRef + "/invoice").with(driver(DRIVER)))
                .andExpect(status().isConflict());

        webhook("whk-" + newId(), tx, "SUCCEEDED", "9.0")
                .andExpect(status().isOk()).andExpect(jsonPath("$.duplicate").value(false));

        mvc.perform(get("/api/payments/" + paymentRef).with(driver(DRIVER)))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));
        mvc.perform(get("/api/payments/" + paymentRef + "/invoice").with(driver(DRIVER)))
                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.invoiceNumber", org.hamcrest.Matchers.startsWith("INV-")));
        verify(rabbit, atLeastOnce()).invoke(any());
    }

    @Test
    void duplicateWebhookIsIgnored() throws Exception {
        String paymentRef = initiate(newId()).get("paymentRef").asText();
        String tx = providerRef(paymentRef);
        String eventId = "whk-" + newId();

        webhook(eventId, tx, "SUCCEEDED", "9.0").andExpect(status().isOk());
        webhook(eventId, tx, "SUCCEEDED", "9.0")
                .andExpect(status().isOk()).andExpect(jsonPath("$.duplicate").value(true));
    }

    @Test
    void invalidSignatureIsRejectedWithoutChange() throws Exception {
        String paymentRef = initiate(newId()).get("paymentRef").asText();
        String tx = providerRef(paymentRef);
        String body = """
                      {"eventId":"whk-x","providerReference":"%s","status":"SUCCEEDED","amount":9.0}""".formatted(tx);

        mvc.perform(post("/api/payments/webhook").contentType(MediaType.APPLICATION_JSON)
                        .header("X-Signature", "deadbeef").content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/payments/" + paymentRef).with(driver(DRIVER)))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void amountMismatchMarksPaymentFailed() throws Exception {
        String paymentRef = initiate(newId()).get("paymentRef").asText();
        webhook("whk-" + newId(), providerRef(paymentRef), "SUCCEEDED", "1.0").andExpect(status().isOk());

        mvc.perform(get("/api/payments/" + paymentRef).with(driver(DRIVER)))
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.failureReason").value("AMOUNT_MISMATCH"));
    }

    @Test
    void unknownProviderReferenceGives404() throws Exception {
        webhook("whk-" + newId(), "tx_unknown", "SUCCEEDED", "9.0").andExpect(status().isNotFound());
    }

    @Test
    void refundRules() throws Exception {
        String paymentRef = initiate(newId()).get("paymentRef").asText();

        // Pas encore payé : non remboursable
        mvc.perform(post("/api/payments/" + paymentRef + "/refunds").with(driver(DRIVER)))
                .andExpect(status().isConflict());

        webhook("whk-" + newId(), providerRef(paymentRef), "SUCCEEDED", "9.0").andExpect(status().isOk());

        // Supérieur au montant payé
        mvc.perform(post("/api/payments/" + paymentRef + "/refunds").with(driver(DRIVER))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":20}"))
                .andExpect(status().isConflict());

        // Partiel puis le reste
        mvc.perform(post("/api/payments/" + paymentRef + "/refunds").with(driver(DRIVER))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":4,\"reason\":\"test\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));
        mvc.perform(get("/api/payments/" + paymentRef).with(driver(DRIVER)))
                .andExpect(jsonPath("$.status").value("PARTIALLY_REFUNDED"));

        mvc.perform(post("/api/payments/" + paymentRef + "/refunds").with(driver(DRIVER)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(5.0));
        mvc.perform(get("/api/payments/" + paymentRef).with(driver(DRIVER)))
                .andExpect(jsonPath("$.status").value("REFUNDED"));

        // Déjà intégralement remboursé
        mvc.perform(post("/api/payments/" + paymentRef + "/refunds").with(driver(DRIVER)))
                .andExpect(status().isConflict());
    }

    @Test
    void refundStaysPendingWhenProviderIsDown() throws Exception {
        String paymentRef = initiate(newId()).get("paymentRef").asText();
        webhook("whk-" + newId(), providerRef(paymentRef), "SUCCEEDED", "9.0").andExpect(status().isOk());
        when(provider.refund(anyString(), anyString(), any())).thenThrow(new ProviderUnavailableException("down"));

        mvc.perform(post("/api/payments/" + paymentRef + "/refunds").with(driver(DRIVER)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void driversOnlySeeTheirOwnPayments() throws Exception {
        String paymentRef = initiate(newId()).get("paymentRef").asText();

        mvc.perform(get("/api/payments/" + paymentRef).with(driver("someone-else")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/payments/me").with(driver("someone-else")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)));
        mvc.perform(get("/api/payments/me").with(driver(DRIVER)))
                .andExpect(jsonPath("$.content[*].paymentRef", hasItem(paymentRef)));
    }

    @Test
    void onlyAdminCanListAllPayments() throws Exception {
        mvc.perform(get("/api/payments").with(driver(DRIVER))).andExpect(status().isForbidden());
        mvc.perform(get("/api/payments").with(admin())).andExpect(status().isOk());
    }

    @Test
    void unknownPaymentGives404() throws Exception {
        mvc.perform(get("/api/payments/PAY-NOPE").with(admin())).andExpect(status().isNotFound());
    }

    @Test
    void openApiContractIsPublicAndDocumentsMs5() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("SmartPark - Payment Service (MS5)"))
                .andExpect(jsonPath("$.servers[0].url").value("/"))
                .andExpect(jsonPath("$.paths['/api/payments/webhook'].post").exists())
                .andExpect(jsonPath("$.paths['/api/payments/{paymentRef}/invoice'].get").exists())
                // le simulateur sandbox reste hors du contrat
                .andExpect(jsonPath("$.paths['/sandbox/transactions']").doesNotExist());
    }
    // ---------- Chapitre 6 : appel OpenFeign vers user-service ----------

    @Test
    void initiationChecksDriverWithUserServiceOnce() throws Exception {
        String res = newId();
        initiate(res);
        mvc.perform(post("/api/payments").with(driver(DRIVER))
                        .contentType(MediaType.APPLICATION_JSON).content(initBody(res, "9.0")))
                .andExpect(status().isOk());
        // la répétition idempotente ne rappelle pas MS1
        verify(users, times(1)).validateDriver(DRIVER);
    }

    @Test
    void deactivatedDriverCannotPay() throws Exception {
        when(users.validateDriver(DRIVER)).thenReturn(new DriverValidation(12L, DRIVER, false, false));
        String res = newId();

        mvc.perform(post("/api/payments").with(driver(DRIVER))
                        .contentType(MediaType.APPLICATION_JSON).content(initBody(res, "9.0")))
                .andExpect(status().isForbidden());
        org.junit.jupiter.api.Assertions.assertTrue(payments.findByReservationRef(res).isEmpty());
        verify(provider, never()).initiate(anyString(), any(), anyString());
    }

    @Test
    void unknownDriverCannotPay() throws Exception {
        FeignException notFound = mock(FeignException.class);
        when(notFound.status()).thenReturn(404);
        when(users.validateDriver(DRIVER)).thenThrow(notFound);

        mvc.perform(post("/api/payments").with(driver(DRIVER))
                        .contentType(MediaType.APPLICATION_JSON).content(initBody(newId(), "9.0")))
                .andExpect(status().isForbidden());
    }

    @Test
    void userServiceDownGives503AndNoPayment() throws Exception {
        FeignException down = mock(FeignException.class);
        when(down.status()).thenReturn(-1);
        when(users.validateDriver(DRIVER)).thenThrow(down);
        String res = newId();

        mvc.perform(post("/api/payments").with(driver(DRIVER))
                        .contentType(MediaType.APPLICATION_JSON).content(initBody(res, "9.0")))
                .andExpect(status().isServiceUnavailable());
        org.junit.jupiter.api.Assertions.assertTrue(payments.findByReservationRef(res).isEmpty());
    }

    @Test
    void serviceAccountSkipsDriverCheck() throws Exception {
        // compte de service du client api-gateway (realm smartpark) : rôle ADMIN
        mvc.perform(post("/api/payments")
                        .with(jwt().jwt(j -> j.subject("service-account-api-gateway")).authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON).content(initBody(newId(), "9.0")))
                .andExpect(status().isCreated());
        verify(users, never()).validateDriver(anyString());
    }
    // ---------- Chapitre 8 : rôles du realm smartpark ----------

    @Test
    void unknownRoleCannotPayForAnotherDriver() throws Exception {
        // l'ancien rôle SERVICE n'existe pas dans le realm : il ne donne aucun droit
        mvc.perform(post("/api/payments")
                        .with(jwt().jwt(j -> j.subject("x")).authorities(new SimpleGrantedAuthority("ROLE_SERVICE")))
                        .contentType(MediaType.APPLICATION_JSON).content(initBody(newId(), "9.0")))
                .andExpect(status().isForbidden());
    }

    @Test
    void actuatorReadIsPublic() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }
}
