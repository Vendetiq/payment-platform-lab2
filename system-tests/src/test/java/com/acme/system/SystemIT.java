package com.acme.system;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SystemIT {

    private static String baseUrl;
    private static TestRestTemplate restTemplate;

    @BeforeAll
    static void setup() {
        baseUrl = System.getProperty("system.baseUrl",
                System.getenv().getOrDefault("SYSTEM_BASE_URL", "http://localhost:8080"));
        restTemplate = new TestRestTemplate();
    }

    @Test
    void fullPaymentLifecycleAgainstRunningServices() {
        String merchantId = "sys-" + UUID.randomUUID().toString().substring(0, 8);

        // 1. tok_ok -> COMPLETED
        Map<String, Object> okReq = Map.of(
                "merchantId", merchantId,
                "amountMinor", 2500,
                "currency", "UAH",
                "cardToken", "tok_ok"
        );
        ResponseEntity<Map> createRes = restTemplate.postForEntity(baseUrl + "/api/payments", okReq, Map.class);
        assertThat(createRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(createRes.getBody()).isNotNull();
        assertThat(createRes.getBody().get("status")).isEqualTo("COMPLETED");
        UUID paymentId = UUID.fromString(createRes.getBody().get("id").toString());

        // 1b. GET /api/payments/{id} -> 200 and unknown -> 404
        ResponseEntity<Map> getRes = restTemplate.getForEntity(baseUrl + "/api/payments/{id}", Map.class, paymentId);
        assertThat(getRes.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(getRes.getBody().get("status")).isEqualTo("COMPLETED");

        ResponseEntity<Map> notFoundRes = restTemplate.getForEntity(
                baseUrl + "/api/payments/{id}", Map.class, UUID.randomUUID());
        assertThat(notFoundRes.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        // 1c. Balance immediately reflects capture (sync ledger call, no Awaitility)
        ResponseEntity<Map> balRes = restTemplate.getForEntity(
                baseUrl + "/api/merchants/{id}/balance?currency=UAH", Map.class, merchantId);
        assertThat(balRes.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(((Number) balRes.getBody().get("balanceMinor")).longValue()).isEqualTo(2500L);

        // 2. tok_decline -> DECLINED
        Map<String, Object> declineReq = Map.of(
                "merchantId", merchantId,
                "amountMinor", 1000,
                "currency", "UAH",
                "cardToken", "tok_decline"
        );
        ResponseEntity<Map> declineRes = restTemplate.postForEntity(baseUrl + "/api/payments", declineReq, Map.class);
        assertThat(declineRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(declineRes.getBody().get("status")).isEqualTo("DECLINED");

        // 3. Amount > 1_000_000 -> FRAUD_REJECTED
        Map<String, Object> fraudReq = Map.of(
                "merchantId", merchantId,
                "amountMinor", 1_500_000,
                "currency", "UAH",
                "cardToken", "tok_ok"
        );
        ResponseEntity<Map> fraudRes = restTemplate.postForEntity(baseUrl + "/api/payments", fraudReq, Map.class);
        assertThat(fraudRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(fraudRes.getBody().get("status")).isEqualTo("FRAUD_REJECTED");

        // 4. tok_error -> 5xx
        Map<String, Object> errorReq = Map.of(
                "merchantId", merchantId,
                "amountMinor", 500,
                "currency", "UAH",
                "cardToken", "tok_error"
        );
        ResponseEntity<Map> errorRes = restTemplate.postForEntity(baseUrl + "/api/payments", errorReq, Map.class);
        assertThat(errorRes.getStatusCode().is5xxServerError()).isTrue();

        // 5. Invalid body -> 400
        Map<String, Object> badReq = Map.of(
                "merchantId", "",
                "amountMinor", -5,
                "currency", "UA",
                "cardToken", "tok_ok"
        );
        ResponseEntity<Map> badRes = restTemplate.postForEntity(baseUrl + "/api/payments", badReq, Map.class);
        assertThat(badRes.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        // 6. Refund COMPLETED -> REFUNDED; second refund -> 409
        ResponseEntity<Map> refundRes = restTemplate.postForEntity(
                baseUrl + "/api/payments/{id}/refund", null, Map.class, paymentId);
        assertThat(refundRes.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(refundRes.getBody().get("status")).isEqualTo("REFUNDED");

        ResponseEntity<Map> secondRefundRes = restTemplate.postForEntity(
                baseUrl + "/api/payments/{id}/refund", null, Map.class, paymentId);
        assertThat(secondRefundRes.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        ResponseEntity<Map> balAfterRefund = restTemplate.getForEntity(
                baseUrl + "/api/merchants/{id}/balance?currency=UAH", Map.class, merchantId);
        assertThat(((Number) balAfterRefund.getBody().get("balanceMinor")).longValue()).isEqualTo(0L);

        // 7. Daily report via facade -> reporting-service (eventually consistent via event feed)
        String today = LocalDate.now(ZoneOffset.UTC).toString();
        Awaitility.await().atMost(Duration.ofSeconds(10)).pollInterval(Duration.ofMillis(500)).untilAsserted(() -> {
            ResponseEntity<Map> reportRes = restTemplate.getForEntity(
                    baseUrl + "/api/reports/daily?merchantId={m}&date={d}", Map.class, merchantId, today);
            assertThat(reportRes.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(((Number) reportRes.getBody().get("paymentsCount")).longValue()).isEqualTo(1L);
            assertThat(((Number) reportRes.getBody().get("completedAmountMinor")).longValue()).isEqualTo(2500L);
            assertThat(((Number) reportRes.getBody().get("refundedAmountMinor")).longValue()).isEqualTo(2500L);
        });

        // 8. VELOCITY rule
        String velToken = "tok_vel_" + UUID.randomUUID().toString().substring(0, 6);
        String velMerchant = "vel-" + UUID.randomUUID().toString().substring(0, 8);
        for (int i = 0; i < 5; i++) {
            Map<String, Object> req = Map.of(
                    "merchantId", velMerchant,
                    "amountMinor", 100,
                    "currency", "UAH",
                    "cardToken", velToken
            );
            ResponseEntity<Map> res = restTemplate.postForEntity(baseUrl + "/api/payments", req, Map.class);
            assertThat(res.getBody().get("status")).isEqualTo("COMPLETED");
        }
        Map<String, Object> sixthReq = Map.of(
                "merchantId", velMerchant,
                "amountMinor", 100,
                "currency", "UAH",
                "cardToken", velToken
        );
        ResponseEntity<Map> sixthRes = restTemplate.postForEntity(baseUrl + "/api/payments", sixthReq, Map.class);
        assertThat(sixthRes.getBody().get("status")).isEqualTo("FRAUD_REJECTED");
    }
}
