package com.acme.ledger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class LedgerIdempotencyIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    TestRestTemplate restTemplate;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void sequentialDuplicateReturns200AndMismatchReturns409() {
        UUID paymentId = UUID.randomUUID();
        String merchantId = "m-idem-" + paymentId.toString().substring(0, 6);
        Map<String, Object> req = Map.of(
                "paymentId", paymentId,
                "merchantId", merchantId,
                "amountMinor", 2500,
                "currency", "UAH"
        );

        ResponseEntity<Map> first = restTemplate.postForEntity("/ledger/captures", req, Map.class);
        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        ResponseEntity<Map> second = restTemplate.postForEntity("/ledger/captures", req, Map.class);
        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.OK);

        Map<String, Object> mismatch = Map.of(
                "paymentId", paymentId,
                "merchantId", merchantId,
                "amountMinor", 9999,
                "currency", "UAH"
        );
        ResponseEntity<Map> conflict = restTemplate.postForEntity("/ledger/captures", mismatch, Map.class);
        assertThat(conflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        Integer rows = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ledger_entries WHERE payment_id = ?", Integer.class, paymentId);
        assertThat(rows).isEqualTo(2);

        ResponseEntity<Map> bal = restTemplate.getForEntity(
                "/ledger/merchants/{m}/balance?currency=UAH", Map.class, merchantId);
        assertThat(((Number) bal.getBody().get("amountMinor")).longValue()).isEqualTo(2500L);
    }

    @Test
    void parallelIdenticalRequestsCreateExactlyTwoEntries() throws Exception {
        UUID paymentId = UUID.randomUUID();
        String merchantId = "m-par-" + paymentId.toString().substring(0, 6);
        Map<String, Object> req = Map.of(
                "paymentId", paymentId,
                "merchantId", merchantId,
                "amountMinor", 4000,
                "currency", "UAH"
        );

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);

        Callable<ResponseEntity<Map>> task = () -> {
            ready.countDown();
            go.await(5, TimeUnit.SECONDS);
            return restTemplate.postForEntity("/ledger/captures", req, Map.class);
        };

        Future<ResponseEntity<Map>> f1 = pool.submit(task);
        Future<ResponseEntity<Map>> f2 = pool.submit(task);
        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        go.countDown();

        ResponseEntity<Map> r1 = f1.get(10, TimeUnit.SECONDS);
        ResponseEntity<Map> r2 = f2.get(10, TimeUnit.SECONDS);
        pool.shutdown();

        assertThat(r1.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(r2.getStatusCode().is2xxSuccessful()).isTrue();

        Integer rows = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ledger_entries WHERE payment_id = ?", Integer.class, paymentId);
        assertThat(rows).isEqualTo(2);
    }
}
