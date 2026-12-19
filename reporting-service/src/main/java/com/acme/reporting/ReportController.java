package com.acme.reporting;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.ZoneOffset;

@RestController
@RequestMapping("/api/reports")
class ReportController {

    private final StatsProjector projector;

    ReportController(StatsProjector projector) {
        this.projector = projector;
    }

    @GetMapping("/daily")
    DailyReportView getDaily(@RequestParam String merchantId,
                             @RequestParam(required = false)
                             @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        LocalDate targetDate = (date != null) ? date : LocalDate.now(ZoneOffset.UTC);
        return projector.dailyReport(merchantId, targetDate);
    }
}
