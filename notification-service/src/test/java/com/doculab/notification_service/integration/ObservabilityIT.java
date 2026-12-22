package com.doculab.notification_service.integration;

import com.doculab.notification_service.support.OtlpCollectorStub;
import com.doculab.notification_service.support.TestcontainersConfiguration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import io.micrometer.registry.otlp.OtlpConfig;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Health endpoint exposure and OTLP metrics push, against a stub collector. */
@SpringBootTest(properties = {
        "management.otlp.metrics.export.enabled=true",
        "management.otlp.metrics.export.step=PT1S"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class ObservabilityIT {

    static final OtlpCollectorStub COLLECTOR = OtlpCollectorStub.start();

    @DynamicPropertySource
    static void collector(DynamicPropertyRegistry registry) {
        registry.add("management.otlp.metrics.export.url", COLLECTOR::url);
    }

    @AfterAll
    static void stop() {
        COLLECTOR.close();
    }

    @Autowired MockMvc mvc;
    @Autowired OtlpConfig otlpConfig;

    @Test
    void exportsTimesInSecondsToMatchDashboardsAndAlerts() {
        assertThat(otlpConfig.baseTimeUnit()).isEqualTo(TimeUnit.SECONDS);
    }

    @Test
    void healthIsPublicAndShowsNoDetails() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
    }

    @Test
    void otherActuatorEndpointsAreNotPublic() throws Exception {
        for (String path : new String[] {"/actuator", "/actuator/env", "/actuator/metrics", "/actuator/heapdump"}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void pushesMetricsWithServiceNameOverOtlp() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());

        Instant deadline = Instant.now().plus(Duration.ofSeconds(15));
        while (Instant.now().isBefore(deadline) && COLLECTOR.exports().stream()
                .noneMatch(e -> e.body().contains("http.server.requests"))) {
            Thread.sleep(200);
        }

        assertThat(COLLECTOR.exports()).isNotEmpty();
        OtlpCollectorStub.Export export = COLLECTOR.exports().stream()
                .filter(e -> e.body().contains("http.server.requests"))
                .findFirst().orElseThrow();
        assertThat(export.contentType()).isEqualTo("application/x-protobuf");
        assertThat(export.body()).contains("service.name").contains("notification-service");
    }
}
