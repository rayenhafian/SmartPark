package com.smartpark.reservation.client;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.smartpark.reservation.exception.*;
import feign.FeignException;
import feign.Request;
import feign.Response;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Traduction des réponses de MS1, MS3 et MS5 : une panne n'est jamais prise pour un accord. */
class FallbackTest {

    @Test
    void ms1() {
        var f = new UserServiceFallback();
        assertThatThrownBy(() -> f.create(http(404)).validateDriver("x")).isInstanceOf(DriverRejectedException.class);
        assertThatThrownBy(() -> f.create(http(503)).validateDriver("x")).isInstanceOf(DependencyUnavailableException.class);
        assertThatThrownBy(() -> f.create(new RuntimeException("timeout")).validateDriver("x"))
                .isInstanceOf(DependencyUnavailableException.class);
    }

    @Test
    void ms3() {
        var f = new ParkingServiceFallback();
        assertThatThrownBy(() -> f.create(http(409)).hold("p", null))
                .isInstanceOf(ConflictException.class).hasMessage("message distant");
        assertThatThrownBy(() -> f.create(http(404)).hold("p", null)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> f.create(http(500)).hold("p", null)).isInstanceOf(DependencyUnavailableException.class);
        assertThatThrownBy(() -> f.create(http(409)).confirm("h")).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> f.create(http(503)).confirm("h")).isInstanceOf(DependencyUnavailableException.class);
        assertThatCode(() -> f.create(http(404)).release("h")).doesNotThrowAnyException();
        assertThatThrownBy(() -> f.create(http(503)).release("h")).isInstanceOf(DependencyUnavailableException.class);
    }

    @Test
    void ms5() {
        var f = new PaymentServiceFallback();
        assertThatThrownBy(() -> f.create(http(503)).initiate(null)).isInstanceOf(DependencyUnavailableException.class);
        assertThatCode(() -> f.create(http(409)).refund("PAY", null)).doesNotThrowAnyException();
        assertThatThrownBy(() -> f.create(http(503)).refund("PAY", null)).isInstanceOf(DependencyUnavailableException.class);
    }

    private static FeignException http(int status) {
        Request request = Request.create(Request.HttpMethod.GET, "/x", Map.of(), null, StandardCharsets.UTF_8, null);
        return FeignException.errorStatus("m", Response.builder().status(status).request(request)
                .headers(Map.of()).body("{\"message\":\"message distant\"}", StandardCharsets.UTF_8).build());
    }
}
