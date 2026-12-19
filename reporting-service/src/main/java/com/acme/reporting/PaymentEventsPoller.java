package com.acme.reporting;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;

@Component
@ConditionalOnProperty(name = "feed.poller.enabled", havingValue = "true", matchIfMissing = true)
class PaymentEventsPoller {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventsPoller.class);

    private final RestClient http;
    private final StatsProjector projector;

    PaymentEventsPoller(RestClient.Builder builder,
                        @Value("${payments.base-url:http://localhost:8080}") String baseUrl,
                        StatsProjector projector) {
        this.http = builder.baseUrl(baseUrl).build();
        this.projector = projector;
    }

    @Scheduled(fixedDelayString = "${feed.poll-interval-ms:500}")
    void poll() {
        long after = projector.lastOffset();
        try {
            List<PaymentEventDto> batch = http.get()
                    .uri("/internal/feed/payment-events?after={after}&limit=100", after)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            if (batch == null || batch.isEmpty()) {
                return;
            }
            long startMs = System.currentTimeMillis();
            for (PaymentEventDto e : batch) {
                projector.apply(e);
            }
            long elapsedMs = System.currentTimeMillis() - startMs;
            log.info("Poller processed {} events (after={} -> lastId={}) in {} ms",
                    batch.size(), after, projector.lastOffset(), elapsedMs);
        } catch (Exception ex) {
            log.warn("Feed poll failed (after={}): {}", after, ex.getMessage());
        }
    }
}
