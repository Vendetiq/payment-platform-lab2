package com.acme.pay.payments.internal;

import com.acme.pay.payments.PaymentCompleted;
import com.acme.pay.payments.PaymentRefunded;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
class PaymentEventJournal {

    private final PaymentEventRepository events;

    PaymentEventJournal(PaymentEventRepository events) {
        this.events = events;
    }

    @EventListener
    void on(PaymentCompleted e) {
        events.save(PaymentEventRecord.completed(e));
    }

    @EventListener
    void on(PaymentRefunded e) {
        events.save(PaymentEventRecord.refunded(e));
    }
}
