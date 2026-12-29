package com.smartpark.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.jayway.jsonpath.JsonPath;
import com.smartpark.reservation.client.ParkingServiceClient;
import com.smartpark.reservation.client.ParkingServiceClient.HoldResponse;
import com.smartpark.reservation.client.PaymentServiceClient;
import com.smartpark.reservation.client.PaymentServiceClient.PaymentInitiation;
import com.smartpark.reservation.client.UserServiceClient;
import com.smartpark.reservation.client.UserServiceClient.DriverValidation;
import com.smartpark.reservation.entity.Reservation;
import com.smartpark.reservation.entity.ReservationStatus;
import com.smartpark.reservation.exception.*;
import com.smartpark.reservation.messaging.PaymentEventListener;
import com.smartpark.reservation.messaging.PaymentResultEvent;
import com.smartpark.reservation.repository.OutboxEventRepository;
import com.smartpark.reservation.repository.ReservationRepository;
import com.smartpark.reservation.scheduler.ReservationScheduler;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Parcours complets de MS4 sur H2, avec MS1, MS3, MS5 et RabbitMQ simulés. */
@SpringBootTest
@AutoConfigureMockMvc
class ReservationFlowIntegrationTest {

    static final String DRIVER = "driver-1";

    @Autowired MockMvc mvc;
    @Autowired ReservationRepository reservations;
    @Autowired OutboxEventRepository outbox;
    @Autowired PaymentEventListener listener;
    @Autowired ReservationScheduler scheduler;
    @MockBean UserServiceClient users;
    @MockBean ParkingServiceClient parking;
    @MockBean PaymentServiceClient payment;
    @MockBean RabbitTemplate rabbit;

    @BeforeEach
    void setUp() {
        reservations.deleteAll();
        outbox.deleteAll();
        when(users.validateDriver(anyString())).thenReturn(new DriverValidation(1L, DRIVER, true, true));
        when(parking.hold(anyString(), any())).thenAnswer(i -> new HoldResponse(
                UUID.randomUUID().toString(), "spot-1", "A-12", null, new BigDecimal("9.0"), "TND"));
        when(payment.initiate(any())).thenAnswer(i -> new PaymentInitiation("PAY-1", "PENDING", "http://pay"));
    }

    // ------------------------------------------------------------------ Création

    @Test
    void creationRetourne201AvecPaiementInitie() throws Exception {
        create(inHours(3)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.spotNumber").value("A-12"))
                .andExpect(jsonPath("$.paymentReference").value("PAY-1"))
                .andExpect(jsonPath("$.checkoutUrl").value("http://pay"));
        assertThat(eventTypes()).containsExactly("reservation.created");
    }

    @Test
    void periodesInvalidesRefusees() throws Exception {
        LocalDateTime start = inHours(3);
        post(DRIVER, start, start.minusHours(1)).andExpect(status().isBadRequest());
        post(DRIVER, start, start.plusHours(25)).andExpect(status().isBadRequest());
        post(DRIVER, inHours(-1), start).andExpect(status().isBadRequest());
        verifyNoInteractions(users, parking, payment);
    }

    @Test
    void sansToken401() throws Exception {
        mvc.perform(get("/api/reservations/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void conducteurDesactive403SansBlocage() throws Exception {
        when(users.validateDriver(anyString())).thenReturn(new DriverValidation(1L, DRIVER, false, false));
        create(inHours(3)).andExpect(status().isForbidden());
        verifyNoInteractions(parking, payment);
    }

    @Test
    void ms1EnPanne503SansBlocage() throws Exception {
        when(users.validateDriver(anyString())).thenThrow(new DependencyUnavailableException("MS1"));
        create(inHours(3)).andExpect(status().isServiceUnavailable());
        verifyNoInteractions(parking, payment);
    }

    @Test
    void aucunePlace409RienEnBase() throws Exception {
        doThrow(new ConflictException("Aucune place disponible")).when(parking).hold(anyString(), any());
        create(inHours(3)).andExpect(status().isConflict());
        assertThat(reservations.count()).isZero();
        verifyNoInteractions(payment);
    }

    @Test
    void ms5EnPanne503PlaceLiberee() throws Exception {
        doThrow(new DependencyUnavailableException("MS5")).when(payment).initiate(any());
        create(inHours(3)).andExpect(status().isServiceUnavailable());
        Reservation r = reservations.findAll().get(0);
        assertThat(r.getStatus()).isEqualTo(ReservationStatus.PAYMENT_FAILED);
        assertThat(r.isReleasePending()).isFalse();
        verify(parking).release(r.getHoldId());
    }

    // ------------------------------------------------------------------ Résultat du paiement

    @Test
    void paiementReussiConfirmeUneSeuleFoisEtDonneLeQrCode() throws Exception {
        Reservation r = created(inHours(3));
        qrCode(r).andExpect(status().isConflict());
        listener.onPaymentResult(succeeded(r));
        listener.onPaymentResult(succeeded(r));
        assertThat(reload(r).getStatus()).isEqualTo(ReservationStatus.CONFIRMED);
        verify(parking, times(1)).confirm(r.getHoldId());
        qrCode(r).andExpect(status().isOk())
                .andExpect(jsonPath("$.code").isNotEmpty())
                .andExpect(jsonPath("$.image").value(org.hamcrest.Matchers.startsWith("data:image/png;base64,")));
        assertThat(eventTypes()).containsExactly("reservation.created", "reservation.confirmed");
    }

    @Test
    void paiementRefuseLibereLaPlace() throws Exception {
        Reservation r = created(inHours(3));
        listener.onPaymentResult(event(r, "PaymentFailed"));
        assertThat(reload(r).getStatus()).isEqualTo(ReservationStatus.PAYMENT_FAILED);
        verify(parking).release(r.getHoldId());
        verify(payment, never()).refund(anyString(), any());
    }

    @Test
    void ms3EnPanneALaConfirmationPuisReprise() throws Exception {
        Reservation r = created(inHours(3));
        doThrow(new DependencyUnavailableException("MS3")).doNothing().when(parking).confirm(anyString());
        listener.onPaymentResult(succeeded(r));
        assertThat(reload(r).getStatus()).isEqualTo(ReservationStatus.PENDING_PAYMENT);
        scheduler.run();
        assertThat(reload(r).getStatus()).isEqualTo(ReservationStatus.CONFIRMED);
    }

    @Test
    void blocageExpireALaConfirmationRembourse() throws Exception {
        Reservation r = created(inHours(3));
        doThrow(new ConflictException("expiré")).when(parking).confirm(anyString());
        listener.onPaymentResult(succeeded(r));
        assertThat(reload(r).getStatus()).isEqualTo(ReservationStatus.EXPIRED);
        verify(payment).refund(eq("PAY-1"), any());
    }

    @Test
    void reservationInconnueEnvoyeeEnDlq() {
        PaymentResultEvent e = new PaymentResultEvent("e", "PaymentSucceeded", "PAY-9", "inconnue", null, null, null);
        assertThatThrownBy(() -> listener.onPaymentResult(e)).isInstanceOf(AmqpRejectAndDontRequeueException.class);
    }

    // ------------------------------------------------------------------ Expiration et annulation

    @Test
    void expirationPuisPaiementTardifRembourse() throws Exception {
        Reservation r = created(inHours(3));
        r = reload(r);
        r.setExpiresAt(inHours(-1));
        reservations.save(r);
        scheduler.run();
        assertThat(reload(r).getStatus()).isEqualTo(ReservationStatus.EXPIRED);
        verify(parking).release(r.getHoldId());

        listener.onPaymentResult(succeeded(r));
        assertThat(reload(r).getStatus()).isEqualTo(ReservationStatus.EXPIRED);
        verify(payment, times(1)).refund(eq("PAY-1"), any());
        assertThat(eventTypes()).containsExactly("reservation.created", "reservation.cancelled");
    }

    @Test
    void annulationConfirmeeRembourseEtRepriseSiMs5EnPanne() throws Exception {
        Reservation r = created(inHours(3));
        listener.onPaymentResult(succeeded(r));
        doThrow(new DependencyUnavailableException("MS5")).doNothing().when(payment).refund(anyString(), any());
        cancel(r, DRIVER).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        assertThat(reload(r).isRefundPending()).isTrue();
        scheduler.run();
        assertThat(reload(r).isRefundPending()).isFalse();
        cancel(r, DRIVER).andExpect(status().isConflict());
    }

    @Test
    void annulationTropTardive409() throws Exception {
        Reservation r = created(inHours(0).plusMinutes(30));
        listener.onPaymentResult(succeeded(r));
        cancel(r, DRIVER).andExpect(status().isConflict());
        assertThat(reload(r).getStatus()).isEqualTo(ReservationStatus.CONFIRMED);
    }

    @Test
    void finDePeriodePasseEnCompleted() throws Exception {
        Reservation r = created(inHours(3));
        listener.onPaymentResult(succeeded(r));
        r = reload(r);
        r.setEndTime(inHours(-1));
        reservations.save(r);
        scheduler.run();
        assertThat(reload(r).getStatus()).isEqualTo(ReservationStatus.COMPLETED);
    }

    // ------------------------------------------------------------------ Droits et consultation

    @Test
    void droitsParConducteurEtAdmin() throws Exception {
        Reservation r = created(inHours(3));
        mvc.perform(get("/api/reservations/" + r.getId()).with(user("driver-2"))).andExpect(status().isForbidden());
        cancel(r, "driver-2").andExpect(status().isForbidden());
        mvc.perform(get("/api/reservations/99999").with(user(DRIVER))).andExpect(status().isNotFound());
        mvc.perform(get("/api/reservations").with(user(DRIVER))).andExpect(status().isForbidden());
        mvc.perform(get("/api/reservations").with(admin())).andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1));
        mvc.perform(get("/api/reservations/me?status=PENDING_PAYMENT").with(user(DRIVER)))
                .andExpect(jsonPath("$.content.length()").value(1));
        mvc.perform(get("/api/reservations/me").with(user("driver-2")))
                .andExpect(jsonPath("$.content.length()").value(0));
    }

    @Test
    void actuatorEtSwaggerPublics() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }

    @Test
    void identifiantDeSuiviReprisOuGenere() throws Exception {
        mvc.perform(get("/api/reservations/me").with(user(DRIVER)).header("X-Correlation-Id", "demo-123"))
                .andExpect(header().string("X-Correlation-Id", "demo-123"));
        // Absent ou invalide : généré, y compris sur un refus 401
        mvc.perform(get("/api/reservations/me").header("X-Correlation-Id", "ligne\nfausse"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("X-Correlation-Id", org.hamcrest.Matchers.matchesPattern("[0-9a-f-]{36}")));
    }

    // ------------------------------------------------------------------ Outils

    private static LocalDateTime inHours(int hours) {
        return LocalDateTime.now(ZoneId.of("Africa/Tunis")).withNano(0).plusHours(hours);
    }

    private static RequestPostProcessor user(String sub) {
        return jwt().jwt(j -> j.subject(sub)).authorities(new SimpleGrantedAuthority("ROLE_USER"));
    }

    private static RequestPostProcessor admin() {
        return jwt().jwt(j -> j.subject("admin")).authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    private ResultActions create(LocalDateTime start) throws Exception {
        return post(DRIVER, start, start.plusHours(3));
    }

    private ResultActions post(String driver, LocalDateTime start, LocalDateTime end) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post("/api/reservations").with(user(driver)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"parkingId\":\"p1\",\"startTime\":\"%s\",\"endTime\":\"%s\"}".formatted(start, end)));
    }

    private Reservation created(LocalDateTime start) throws Exception {
        String body = create(start).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Integer id = JsonPath.read(body, "$.reservationId");
        return reservations.findById(id.longValue()).orElseThrow();
    }

    private ResultActions cancel(Reservation r, String driver) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post("/api/reservations/" + r.getId() + "/cancel").with(user(driver)));
    }

    private ResultActions qrCode(Reservation r) throws Exception {
        return mvc.perform(get("/api/reservations/" + r.getId() + "/qrcode").with(user(DRIVER)));
    }

    private Reservation reload(Reservation r) {
        return reservations.findById(r.getId()).orElseThrow();
    }

    private java.util.List<String> eventTypes() {
        return outbox.findAll().stream().map(e -> e.getRoutingKey()).toList();
    }

    private static PaymentResultEvent succeeded(Reservation r) {
        return event(r, "PaymentSucceeded");
    }

    private static PaymentResultEvent event(Reservation r, String type) {
        return new PaymentResultEvent("evt", type, "PAY-1", r.getReservationRef(), r.getAmount(), "TND",
                type.equals("PaymentFailed") ? "DECLINED" : null);
    }
}
