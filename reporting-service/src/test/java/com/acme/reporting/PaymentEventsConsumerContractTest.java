package com.acme.reporting;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "feed.poller.enabled=false")
@Testcontainers
class PaymentEventsConsumerContractTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    StatsProjector projector;

    @Test
    void consumesContractEventsIdempotently() throws Exception {
        PaymentEventDto completed = readContract("v1-payment-completed.json");
        PaymentEventDto refunded = readContract("v1-payment-refunded.json");

        projector.apply(completed);
        projector.apply(completed); // duplicate delivery must be ignored
        projector.apply(refunded);

        DailyReportView view = projector.dailyReport("m-contract", LocalDate.of(2026, 12, 19));
        assertThat(view.paymentsCount()).isEqualTo(1L);
        assertThat(view.completedAmountMinor()).isEqualTo(2500L);
        assertThat(view.refundedAmountMinor()).isEqualTo(2500L);
        assertThat(projector.lastOffset()).isEqualTo(2L);
    }

    private PaymentEventDto readContract(String fileName) throws Exception {
        Path p = Path.of("../contracts/payment-events", fileName);
        if (!Files.exists(p)) {
            p = Path.of("contracts/payment-events", fileName);
        }
        return objectMapper.readValue(Files.readString(p), PaymentEventDto.class);
    }
}
