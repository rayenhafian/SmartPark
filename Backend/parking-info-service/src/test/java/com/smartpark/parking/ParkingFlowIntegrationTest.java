package com.smartpark.parking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.jayway.jsonpath.JsonPath;
import com.smartpark.parking.config.DemoData;
import com.smartpark.parking.entity.*;
import com.smartpark.parking.messaging.*;
import com.smartpark.parking.repository.*;
import com.smartpark.parking.scheduler.CleanupScheduler;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Parcours complets de MS3 sur H2, RabbitMQ simulé. Données : parkings de démonstration (parking-1 à parking-3). */
@SpringBootTest
@AutoConfigureMockMvc
class ParkingFlowIntegrationTest {

    static final ZoneId TUNIS = ZoneId.of("Africa/Tunis");
    static final RequestPostProcessor DRIVER = user("driver-1", "USER");
    static final RequestPostProcessor OTHER = user("driver-2", "USER");
    static final RequestPostProcessor ADMIN = user("admin", "ADMIN");
    static final RequestPostProcessor SENSOR = user("sensor", "SENSOR");

    @Autowired MockMvc mvc;
    @Autowired ParkingRepository parkings;
    @Autowired ParkingSpotRepository spots;
    @Autowired SpotHoldRepository holds;
    @Autowired SensorEventRepository sensorEvents;
    @Autowired OutboxEventRepository outbox;
    @Autowired DemoData demo;
    @Autowired CleanupScheduler cleanup;
    @Autowired OutboxPublisher publisher;
    @Autowired ReservationEventListener listener;
    @MockBean RabbitTemplate rabbit;

    @BeforeEach
    void setUp() {
        holds.deleteAll();
        sensorEvents.deleteAll();
        outbox.deleteAll();
        spots.deleteAll();
        parkings.deleteAll();
        demo.run(null);
    }

    // ------------------------------------------------------------------ Consultation

    @Test
    void sansToken401EtSwaggerPublic() throws Exception {
        mvc.perform(get("/api/parkings")).andExpect(status().isUnauthorized());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
        mvc.perform(get("/actuator/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.components.parkingData.details.activeParkings").value(3));
    }

    @Test
    void rechercheParVilleEtParDistance() throws Exception {
        call(get("/api/parkings").param("city", "tunis"), DRIVER).andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2));
        call(get("/api/parkings").param("lat", "36.80").param("lng", "10.18").param("radiusKm", "10"), DRIVER)
                .andExpect(jsonPath("$.content[*].id", contains("parking-1", "parking-2")))
                .andExpect(jsonPath("$.content[0].distanceKm").value(0.0))
                .andExpect(jsonPath("$.content[1].distanceKm", allOf(greaterThan(5.0), lessThan(7.0))));
        call(get("/api/parkings").param("lat", "36.80").param("lng", "10.18").param("radiusKm", "2"), DRIVER)
                .andExpect(jsonPath("$.totalElements").value(1));
        call(get("/api/parkings").param("lat", "36.80"), DRIVER).andExpect(status().isBadRequest());
        call(get("/api/parkings").param("size", "0"), DRIVER).andExpect(status().isBadRequest());
    }

    @Test
    void parkingDesactiveCacheAuConducteur() throws Exception {
        json(patch("/api/parkings/parking-1/status"), ADMIN, "{\"active\":false}").andExpect(status().isOk());
        call(get("/api/parkings").param("city", "Tunis"), DRIVER).andExpect(jsonPath("$.totalElements").value(1));
        call(get("/api/parkings").param("city", "Tunis"), ADMIN).andExpect(jsonPath("$.totalElements").value(2));
        hold(ref(), at(9), at(12)).andExpect(status().isConflict());
        availability("parking-1", at(9), at(12)).andExpect(jsonPath("$.open").value(false))
                .andExpect(jsonPath("$.availableSpots").value(0));
    }

    @Test
    void detailsIntrouvable404() throws Exception {
        call(get("/api/parkings/parking-1"), DRIVER).andExpect(status().isOk())
                .andExpect(jsonPath("$.openingHours.length()").value(7))
                .andExpect(jsonPath("$.tariffs[0].pricePerHour").value(3.0));
        call(get("/api/parkings/inconnu"), DRIVER).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.path").value("/api/parkings/inconnu"));
    }

    // ------------------------------------------------------------------ Administration

    @Test
    void creationReserveeAAdminEtValidee() throws Exception {
        json(post("/api/parkings"), DRIVER, parking("Nouveau", 2, "3")).andExpect(status().isForbidden());
        json(post("/api/parkings"), ADMIN, parking("Nouveau", 2, "-1")).andExpect(status().isBadRequest());
        json(post("/api/parkings"), ADMIN, "{}").andExpect(status().isBadRequest());
        json(post("/api/parkings"), ADMIN, parking("Nouveau", 2, "3").replace("18:00", "07:00"))
                .andExpect(status().isBadRequest());
        json(post("/api/parkings"), ADMIN, parking("Nouveau", 2, "3")).andExpect(status().isCreated());
        json(post("/api/parkings"), ADMIN, parking("nouveau", 2, "3")).andExpect(status().isConflict());
    }

    @Test
    void capaciteEtNumeroDePlace() throws Exception {
        String id = read(json(post("/api/parkings"), ADMIN, parking("Petit", 2, "3")), "$.id");
        String url = "/api/parkings/" + id + "/spots";
        json(post(url), DRIVER, "{\"spotNumber\":\"B-1\"}").andExpect(status().isForbidden());
        json(post(url), ADMIN, "{\"spotNumber\":\"B-1\"}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("STANDARD")).andExpect(jsonPath("$.status").value("FREE"));
        json(post(url), ADMIN, "{\"spotNumber\":\"b-1\"}").andExpect(status().isConflict());
        json(post(url), ADMIN, "{\"spotNumber\":\"B-2\",\"type\":\"PMR\"}").andExpect(status().isCreated());
        json(post(url), ADMIN, "{\"spotNumber\":\"B-3\"}").andExpect(status().isConflict());
        json(put("/api/parkings/" + id), ADMIN, parking("Petit", 1, "3")).andExpect(status().isConflict());
        json(put("/api/parkings/" + id), ADMIN, parking("Petit", 5, "4")).andExpect(status().isOk())
                .andExpect(jsonPath("$.tariffs[0].pricePerHour").value(4));
        json(put("/api/parkings/inconnu"), ADMIN, parking("X", 5, "4")).andExpect(status().isNotFound());
    }

    @Test
    void placeHorsServiceEtSuppression() throws Exception {
        ParkingSpot spot = spot("parking-1", 0);
        String url = "/api/spots/" + spot.getId();
        json(put(url), DRIVER, "{\"type\":\"STANDARD\",\"outOfService\":true}").andExpect(status().isForbidden());
        json(put(url), ADMIN, "{\"type\":\"STANDARD\",\"outOfService\":true}").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OUT_OF_SERVICE"));
        holdSpot(ref(), spot.getId()).andExpect(status().isConflict());
        call(get("/api/parkings/parking-1/spots").param("status", "OUT_OF_SERVICE"), DRIVER)
                .andExpect(jsonPath("$.length()").value(1));
        json(put(url), ADMIN, "{\"type\":\"STANDARD\",\"outOfService\":false}")
                .andExpect(jsonPath("$.status").value("FREE"));

        String holdId = read(holdSpot(ref(), spot.getId()), "$.holdId");
        call(delete(url), ADMIN).andExpect(status().isConflict());
        call(delete("/api/holds/" + holdId), DRIVER).andExpect(status().isNoContent());
        call(delete(url), ADMIN).andExpect(status().isNoContent());
        call(delete(url), ADMIN).andExpect(status().isNotFound());
    }

    // ------------------------------------------------------------------ Blocages (MS4)

    @Test
    void blocageCalculeLeMontantEtEstIdempotent() throws Exception {
        String ref = ref();
        String first = read(hold(ref, at(9), at(12)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(9.0)).andExpect(jsonPath("$.currency").value("TND"))
                .andExpect(jsonPath("$.spotNumber").value("A-01")), "$.holdId");
        hold(ref, at(9), at(12)).andExpect(status().isOk()).andExpect(jsonPath("$.holdId").value(first));
        hold(ref, at(9), at(13)).andExpect(status().isConflict());
        assertThat(holds.count()).isEqualTo(1);
        availability("parking-1", at(9), at(12)).andExpect(jsonPath("$.availableSpots").value(9));
        availability("parking-1", at(12), at(14)).andExpect(jsonPath("$.availableSpots").value(10));
    }

    @Test
    void periodesEtRessourcesInvalides() throws Exception {
        hold(ref(), at(12), at(9)).andExpect(status().isBadRequest());
        hold(ref(), now().minusHours(2), at(9)).andExpect(status().isBadRequest());
        holdOn("inconnu", ref(), null, at(9), at(12), DRIVER).andExpect(status().isNotFound());
        holdOn("parking-1", ref(), "inconnue", at(9), at(12), DRIVER).andExpect(status().isNotFound());
        // parking-2 : 07:00 - 22:00
        holdOn("parking-2", ref(), null, at(20), at(22), DRIVER).andExpect(status().isCreated());
        holdOn("parking-2", ref(), null, at(21), at(23), DRIVER).andExpect(status().isBadRequest());
        // parking-1 : ouvert en continu, la période peut passer minuit
        hold(ref(), at(22), at(22).plusHours(5)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(15.0));
    }

    @Test
    void memePlaceRefuseeSiChevauchement() throws Exception {
        String id = spot("parking-1", 0).getId();
        holdSpot(ref(), id).andExpect(status().isCreated());
        holdOn("parking-1", ref(), id, at(11), at(13), OTHER).andExpect(status().isConflict());
        holdOn("parking-1", ref(), id, at(12), at(13), OTHER).andExpect(status().isCreated());
    }

    @Test
    void placePmrJamaisAttribueeAutomatiquement() throws Exception {
        for (int i = 0; i < 9; i++) { // 8 STANDARD, puis ELECTRIC
            hold(ref(), at(9), at(12)).andExpect(status().isCreated())
                    .andExpect(jsonPath("$.amount").value(i < 8 ? 9.0 : 12.0));
        }
        hold(ref(), at(9), at(12)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Aucune place disponible"));
        availability("parking-1", at(9), at(12)).andExpect(jsonPath("$.availableByType.PMR").value(1));
    }

    @Test
    void demandesSimultaneesUneSeuleGagne() throws Exception {
        String id = spot("parking-1", 0).getId();
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Callable<Integer>> calls = Collections.nCopies(8,
                    () -> holdSpot(ref(), id).andReturn().getResponse().getStatus());
            List<Integer> codes = new ArrayList<>();
            for (Future<Integer> f : pool.invokeAll(calls)) {
                codes.add(f.get());
            }
            assertThat(codes).containsOnlyOnce(201).filteredOn(c -> c == 409).hasSize(7);
        } finally {
            pool.shutdownNow();
        }
        assertThat(holds.count()).isEqualTo(1);
    }

    @Test
    void confirmationReserveeAuCompteDeService() throws Exception {
        String id = read(hold(ref(), at(9), at(12)), "$.holdId");
        call(post("/api/holds/" + id + "/confirm"), DRIVER).andExpect(status().isForbidden());
        for (int i = 0; i < 2; i++) { // idempotent
            call(post("/api/holds/" + id + "/confirm"), ADMIN).andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CONFIRMED")).andExpect(jsonPath("$.expiresAt").value(nullValue()));
        }
        call(post("/api/holds/inconnu/confirm"), ADMIN).andExpect(status().isNotFound());
        cleanup.cleanUp();
        assertThat(holds.count()).isEqualTo(1);
    }

    @Test
    void liberationParLeProprietaireSeulement() throws Exception {
        String id = read(hold(ref(), at(9), at(12)), "$.holdId");
        call(delete("/api/holds/" + id), OTHER).andExpect(status().isForbidden());
        call(delete("/api/holds/" + id), SENSOR).andExpect(status().isForbidden());
        call(delete("/api/holds/" + id), DRIVER).andExpect(status().isNoContent());
        call(delete("/api/holds/" + id), DRIVER).andExpect(status().isNotFound());
    }

    @Test
    void blocageExpireIgnorePuisSupprime() throws Exception {
        ParkingSpot spot = spot("parking-1", 0);
        SpotHold old = holds.save(new SpotHold(ref(), spot, "driver-1", at(9), at(12), now().minusMinutes(1),
                new BigDecimal("9"), "TND"));
        call(post("/api/holds/" + old.getId() + "/confirm"), ADMIN).andExpect(status().isConflict());
        holdSpot(ref(), spot.getId()).andExpect(status().isCreated());
        cleanup.cleanUp();
        assertThat(holds.existsById(old.getId())).isFalse();
        assertThat(holds.count()).isEqualTo(1);
    }

    // ------------------------------------------------------------------ Capteurs et RabbitMQ

    @Test
    void capteurIdempotentEtOrdonne() throws Exception {
        String spotId = spot("parking-1", 0).getId();
        LocalDateTime t = now().minusMinutes(10);
        sensor("e1", spotId, true, t, DRIVER).andExpect(status().isForbidden());
        sensor("e1", spotId, true, t, SENSOR).andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("APPLIED")).andExpect(jsonPath("$.availableSpots").value(9));
        sensor("e1", spotId, true, t, SENSOR).andExpect(jsonPath("$.result").value("DUPLICATE"));
        sensor("e0", spotId, false, t.minusMinutes(5), SENSOR).andExpect(jsonPath("$.result").value("IGNORED"));
        sensor("e2", spotId, true, t.plusMinutes(1), SENSOR).andExpect(jsonPath("$.result").value("APPLIED"));
        assertThat(outbox.count()).isEqualTo(1); // e2 ne change pas l'occupation
        sensor("e3", spotId, false, t.plusMinutes(2), SENSOR).andExpect(jsonPath("$.availableSpots").value(10));
        assertThat(outbox.count()).isEqualTo(2);
        sensor("e4", spotId, false, now().plusHours(1), SENSOR).andExpect(status().isBadRequest());
        sensor("e5", "inconnue", false, t, SENSOR).andExpect(status().isNotFound());
    }

    @Test
    void placeOccupeeIndisponibleMaintenantMaisReservablePlusTard() throws Exception {
        String spotId = spot("parking-1", 0).getId();
        sensor("e1", spotId, true, now().minusMinutes(1), SENSOR).andExpect(status().isOk());
        holdOn("parking-1", ref(), spotId, now(), now().plusHours(1), DRIVER).andExpect(status().isConflict());
        holdSpot(ref(), spotId).andExpect(status().isCreated());
    }

    @Test
    void rabbitEnPanneAucunePerte() throws Exception {
        sensor("e1", spot("parking-1", 0).getId(), true, now().minusMinutes(1), SENSOR).andExpect(status().isOk());
        when(rabbit.invoke(any())).thenThrow(new org.springframework.amqp.AmqpException("panne")).thenReturn(null);
        publisher.publishPending();
        assertThat(outbox.findAll().get(0).isPublished()).isFalse();
        publisher.publishPending();
        assertThat(outbox.findAll().get(0).isPublished()).isTrue();
    }

    @Test
    void reservationAnnuleeLibereLaPlace() throws Exception {
        String ref = ref();
        hold(ref, at(9), at(12)).andExpect(status().isCreated());
        ReservationCancelledEvent event = new ReservationCancelledEvent("evt-1", "ReservationCancelled", ref);
        listener.onReservationCancelled(event);
        listener.onReservationCancelled(event); // déjà libérée : sans effet
        assertThat(holds.count()).isZero();
        assertThatThrownBy(() -> listener.onReservationCancelled(new ReservationCancelledEvent("e", "Autre", ref)))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
    }

    @Test
    void identifiantDeSuiviReprisOuGenere() throws Exception {
        mvc.perform(get("/api/parkings").with(DRIVER).header("X-Correlation-Id", "demo-1"))
                .andExpect(header().string("X-Correlation-Id", "demo-1"));
        mvc.perform(get("/api/parkings")).andExpect(header().exists("X-Correlation-Id"));
    }

    // ------------------------------------------------------------------ Outils

    static RequestPostProcessor user(String sub, String role) {
        return jwt().jwt(j -> j.subject(sub)).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    static LocalDateTime now() {
        return LocalDateTime.now(TUNIS).withNano(0);
    }

    /** Dans 3 jours, à l'heure donnée. */
    static LocalDateTime at(int hour) {
        return LocalDate.now(TUNIS).plusDays(3).atTime(hour, 0);
    }

    static String ref() {
        return UUID.randomUUID().toString();
    }

    ParkingSpot spot(String parkingId, int index) {
        return spots.findByParkingIdOrderBySpotNumber(parkingId).get(index);
    }

    ResultActions call(MockHttpServletRequestBuilder req, RequestPostProcessor who) throws Exception {
        return mvc.perform(req.with(who));
    }

    ResultActions json(MockHttpServletRequestBuilder req, RequestPostProcessor who, String body) throws Exception {
        return call(req.contentType(MediaType.APPLICATION_JSON).content(body), who);
    }

    ResultActions availability(String id, LocalDateTime start, LocalDateTime end) throws Exception {
        return call(get("/api/parkings/" + id + "/availability").param("start", iso(start)).param("end", iso(end)), DRIVER)
                .andExpect(status().isOk());
    }

    ResultActions hold(String ref, LocalDateTime start, LocalDateTime end) throws Exception {
        return holdOn("parking-1", ref, null, start, end, DRIVER);
    }

    ResultActions holdSpot(String ref, String spotId) throws Exception {
        return holdOn("parking-1", ref, spotId, at(9), at(12), DRIVER);
    }

    ResultActions holdOn(String parkingId, String ref, String spotId, LocalDateTime start, LocalDateTime end,
                         RequestPostProcessor who) throws Exception {
        return json(post("/api/parkings/" + parkingId + "/holds"), who, """
                {"reservationRef":"%s","spotId":%s,"startTime":"%s","endTime":"%s","holdDurationMinutes":10}"""
                .formatted(ref, spotId == null ? "null" : '"' + spotId + '"', iso(start), iso(end)));
    }

    ResultActions sensor(String eventId, String spotId, boolean occupied, LocalDateTime t, RequestPostProcessor who)
            throws Exception {
        return json(post("/api/sensors/occupancy"), who, """
                {"eventId":"%s","parkingId":"parking-1","spotId":"%s","occupied":%s,"timestamp":"%s","source":"SIMULATOR"}"""
                .formatted(eventId, spotId, occupied, iso(t)));
    }

    static String parking(String name, int capacity, String price) {
        return """
                {"name":"%s","address":"Rue de la Démo","city":"Bizerte","latitude":37.27,"longitude":9.87,
                 "totalCapacity":%d,"openingHours":[{"dayOfWeek":"MONDAY","openTime":"08:00","closeTime":"18:00"}],
                 "tariffs":[{"label":"STANDARD","pricePerHour":%s}],"attributes":{"couvert":"oui"}}"""
                .formatted(name, capacity, price);
    }

    static String iso(LocalDateTime t) {
        return t.format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE_TIME);
    }

    static String read(ResultActions result, String path) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), path);
    }
}
