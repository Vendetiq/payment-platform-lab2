package com.acme.pay.payments.internal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/internal/feed")
class PaymentEventFeedController {

    private final PaymentEventRepository events;
    private final long minAgeSeconds;

    PaymentEventFeedController(PaymentEventRepository events,
                               @Value("${feed.min-age-seconds:2}") long minAgeSeconds) {
        this.events = events;
        this.minAgeSeconds = minAgeSeconds;
    }

    record PaymentEventDto(
            long id,
            UUID eventId,
            String eventType,
            UUID paymentId,
            String merchantId,
            long amountMinor,
            String currency,
            Instant occurredAt,
            int schemaVersion
    ) {}

    @GetMapping("/payment-events")
    List<PaymentEventDto> feed(@RequestParam(defaultValue = "0") long after,
                               @RequestParam(defaultValue = "100") int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), 500);
        Instant cutoff = minAgeSeconds <= 0
                ? Instant.now().plusSeconds(60)
                : Instant.now().minusSeconds(minAgeSeconds);

        return events.findFeed(after, cutoff, PageRequest.of(0, safeLimit)).stream()
                .map(e -> new PaymentEventDto(
                        e.getId(),
                        e.getEventId(),
                        e.getEventType(),
                        e.getPaymentId(),
                        e.getMerchantId(),
                        e.getAmountMinor(),
                        e.getCurrency().trim(),
                        e.getOccurredAt(),
                        e.getSchemaVersion()
                ))
                .toList();
    }
}
