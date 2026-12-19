package com.acme.pay.facade;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/reports")
class ReportsFacadeController {

    private final RestClient http;

    ReportsFacadeController(RestClient.Builder builder,
                            @Value("${reporting.base-url:http://localhost:8081}") String baseUrl) {
        this.http = builder.baseUrl(baseUrl).build();
    }

    @GetMapping(value = "/daily", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<String> getDaily(@RequestParam String merchantId,
                                    @RequestParam(required = false) String date) {
        try {
            String body = http.get()
                    .uri(uriBuilder -> {
                        var b = uriBuilder.path("/api/reports/daily")
                                .queryParam("merchantId", merchantId);
                        if (date != null && !date.isBlank()) {
                            b.queryParam("date", date);
                        }
                        return b.build();
                    })
                    .retrieve()
                    .body(String.class);
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body);
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Reporting service unavailable", ex);
        }
    }
}
