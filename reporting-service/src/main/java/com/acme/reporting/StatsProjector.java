package com.acme.reporting;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

@Service
public class StatsProjector {

    public static final String CONSUMER_NAME = "payment-events";

    private final DailyMerchantStatsRepository statsRepository;
    private final ProcessedEventRepository processedRepository;
    private final ConsumerOffsetRepository offsetRepository;

    public StatsProjector(DailyMerchantStatsRepository statsRepository,
                          ProcessedEventRepository processedRepository,
                          ConsumerOffsetRepository offsetRepository) {
        this.statsRepository = statsRepository;
        this.processedRepository = processedRepository;
        this.offsetRepository = offsetRepository;
    }

    @Transactional
    public void apply(PaymentEventDto e) {
        if (processedRepository.existsById(e.eventId())) {
            advanceOffset(e.id());
            return;
        }

        LocalDate day = LocalDate.ofInstant(e.occurredAt(), ZoneOffset.UTC);
        DailyMerchantStatsId id = new DailyMerchantStatsId(e.merchantId(), day);
        DailyMerchantStatsEntity stats = statsRepository.findById(id)
                .orElseGet(() -> new DailyMerchantStatsEntity(e.merchantId(), day, 0, 0, 0));

        if ("PaymentCompleted".equals(e.eventType())) {
            stats.setPaymentsCount(stats.getPaymentsCount() + 1);
            stats.setCompletedAmountMinor(stats.getCompletedAmountMinor() + e.amountMinor());
        } else if ("PaymentRefunded".equals(e.eventType())) {
            stats.setRefundedAmountMinor(stats.getRefundedAmountMinor() + e.amountMinor());
        }

        statsRepository.save(stats);
        processedRepository.save(new ProcessedEventEntity(e.eventId(), Instant.now()));
        advanceOffset(e.id());
    }

    @Transactional(readOnly = true)
    public long lastOffset() {
        return offsetRepository.findById(CONSUMER_NAME)
                .map(ConsumerOffsetEntity::getLastId)
                .orElse(0L);
    }

    @Transactional(readOnly = true)
    public DailyReportView dailyReport(String merchantId, LocalDate day) {
        DailyMerchantStatsEntity stats = statsRepository.findById(new DailyMerchantStatsId(merchantId, day))
                .orElseGet(() -> new DailyMerchantStatsEntity(merchantId, day, 0, 0, 0));
        return new DailyReportView(
                stats.getMerchantId(),
                stats.getDay(),
                stats.getPaymentsCount(),
                stats.getCompletedAmountMinor(),
                stats.getRefundedAmountMinor()
        );
    }

    private void advanceOffset(long eventSequenceId) {
        ConsumerOffsetEntity offset = offsetRepository.findById(CONSUMER_NAME)
                .orElseGet(() -> new ConsumerOffsetEntity(CONSUMER_NAME, 0L));
        if (eventSequenceId > offset.getLastId()) {
            offset.setLastId(eventSequenceId);
        }
        offsetRepository.save(offset);
    }
}
