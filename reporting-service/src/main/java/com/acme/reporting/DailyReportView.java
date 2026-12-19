package com.acme.reporting;

import java.time.LocalDate;

public record DailyReportView(
        String merchantId,
        LocalDate day,
        long paymentsCount,
        long completedAmountMinor,
        long refundedAmountMinor
) {}
