package com.acme.pay;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "ledger.mode=local",
                "feed.min-age-seconds=0"
        }
)
@Testcontainers
class PaymentEventsFeedContractTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    TestRestTemplate restTemplate;

    @Autowired
    ObjectMapper objectMapper;

    @Test
    void feedEmitsPaymentCompletedMatchingPublishedContract() throws Exception {
        Map<String, Object> req = Map.of(
                "merchantId", "m-contract",
                "amountMinor", 2500,
                "currency", "UAH",
                "cardToken", "tok_ok"
        );
        ResponseEntity<Map> created = restTemplate.postForEntity("/api/payments", req, Map.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        ResponseEntity<String> feedResp = restTemplate.getForEntity(
                "/internal/feed/payment-events?after=0&limit=100", String.class);
        assertThat(feedResp.getStatusCode()).isEqualTo(HttpStatus.OK);

        JsonNode feedArray = objectMapper.readTree(feedResp.getBody());
        assertThat(feedArray.isArray()).isTrue();
        assertThat(feedArray.size()).isGreaterThanOrEqualTo(1);
        JsonNode actualEvent = feedArray.get(feedArray.size() - 1);

        Path contractPath = Path.of("../contracts/payment-events/v1-payment-completed.json");
        if (!Files.exists(contractPath)) {
            contractPath = Path.of("contracts/payment-events/v1-payment-completed.json");
        }
        JsonNode contract = objectMapper.readTree(Files.readString(contractPath));

        // Verify all contract field names exist in emitted event
        Iterator<String> expectedFields = contract.fieldNames();
        while (expectedFields.hasNext()) {
            String field = expectedFields.next();
            assertThat(actualEvent.hasNonNull(field))
                    .as("Missing contract field '%s' in feed event", field)
                    .isTrue();
        }

        // Verify static/domain contract values with JSONAssert LENIENT
        String expectedSubset = """
                {
                  "eventType": "PaymentCompleted",
                  "merchantId": "m-contract",
                  "amountMinor": 2500,
                  "currency": "UAH",
                  "schemaVersion": 1
                }
                """;
        JSONAssert.assertEquals(expectedSubset, actualEvent.toString(), JSONCompareMode.LENIENT);
    }
}
