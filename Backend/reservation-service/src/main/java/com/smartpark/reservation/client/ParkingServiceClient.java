package com.smartpark.reservation.client;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/** MS4 -> MS3 : bloquer, confirmer, libérer une place (doc 5.3.3). Appels idempotents. */
@FeignClient(name = "parking-info-service", configuration = RetryOnceConfig.class,
        fallbackFactory = ParkingServiceFallback.class,
        primary = false) // le profil "mock-ms3" peut le remplacer
public interface ParkingServiceClient {

    @PostMapping("/api/parkings/{parkingId}/holds")
    HoldResponse hold(@PathVariable("parkingId") String parkingId, @RequestBody HoldRequest request);

    @PostMapping("/api/holds/{holdId}/confirm")
    void confirm(@PathVariable("holdId") String holdId);

    @DeleteMapping("/api/holds/{holdId}")
    void release(@PathVariable("holdId") String holdId);

    record HoldRequest(String reservationRef, String spotId, LocalDateTime startTime, LocalDateTime endTime,
                       long holdDurationMinutes) {}

    record HoldResponse(String holdId, String spotId, String spotNumber, LocalDateTime expiresAt,
                        BigDecimal amount, String currency) {}
}
