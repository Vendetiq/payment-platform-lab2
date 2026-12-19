package com.acme.pay.payments.internal;

import com.acme.pay.payments.PaymentCompleted;
import com.acme.pay.payments.PaymentRefunded;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_events", schema = "payments")
public class PaymentEventRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, unique = true)
    private UUID eventId;

    @Column(name = "event_type", nullable = false, length = 64)
    private String eventType;

    @Column(name = "payment_id", nullable = false)
    private UUID paymentId;

    @Column(name = "merchant_id", nullable = false, length = 64)
    private String merchantId;

    @Column(name = "amount_minor", nullable = false)
    private long amountMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency", nullable = false, length = 3, columnDefinition = "char(3)")
    private String currency;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "schema_version", nullable = false)
    private int schemaVersion = 1;

    public PaymentEventRecord() {}

    public PaymentEventRecord(UUID eventId, String eventType, UUID paymentId, String merchantId,
                              long amountMinor, String currency, Instant occurredAt, int schemaVersion) {
        this.eventId = eventId;
        this.eventType = eventType;
        this.paymentId = paymentId;
        this.merchantId = merchantId;
        this.amountMinor = amountMinor;
        this.currency = currency;
        this.occurredAt = occurredAt;
        this.schemaVersion = schemaVersion;
    }

    public static PaymentEventRecord completed(PaymentCompleted e) {
        return new PaymentEventRecord(
                UUID.randomUUID(),
                "PaymentCompleted",
                e.paymentId().value(),
                e.merchantId().value(),
                e.amount().amountMinor(),
                e.amount().currency(),
                e.completedAt(),
                1
        );
    }

    public static PaymentEventRecord refunded(PaymentRefunded e) {
        return new PaymentEventRecord(
                UUID.randomUUID(),
                "PaymentRefunded",
                e.paymentId().value(),
                e.merchantId().value(),
                e.amount().amountMinor(),
                e.amount().currency(),
                e.refundedAt(),
                1
        );
    }

    public Long getId() { return id; }
    public UUID getEventId() { return eventId; }
    public String getEventType() { return eventType; }
    public UUID getPaymentId() { return paymentId; }
    public String getMerchantId() { return merchantId; }
    public long getAmountMinor() { return amountMinor; }
    public String getCurrency() { return currency; }
    public Instant getOccurredAt() { return occurredAt; }
    public int getSchemaVersion() { return schemaVersion; }
}
