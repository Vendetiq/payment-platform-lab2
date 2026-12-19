package com.acme.ledger;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class LedgerService {

    private final LedgerEntryRepository repository;

    public LedgerService(LedgerEntryRepository repository) {
        this.repository = repository;
    }

    public record OperationResult(
            boolean created,
            UUID paymentId,
            String merchantId,
            String operation,
            long amountMinor,
            String currency
    ) {}

    @Transactional
    public OperationResult recordCapture(UUID paymentId, String merchantId, long amountMinor, String currency) {
        return recordOperation(paymentId, merchantId, amountMinor, currency.toUpperCase(), "CAPTURE");
    }

    @Transactional
    public OperationResult recordRefund(UUID paymentId, String merchantId, long amountMinor, String currency) {
        return recordOperation(paymentId, merchantId, amountMinor, currency.toUpperCase(), "REFUND");
    }

    @Transactional(readOnly = true)
    public OperationResult resolveExisting(UUID paymentId, String merchantId, long amountMinor, String currency, String operation) {
        String normalizedCurrency = currency.toUpperCase();
        List<LedgerEntryEntity> existing = repository.findByPaymentIdAndOperation(paymentId, operation);
        if (existing.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Concurrent conflict without persisted entries");
        }
        verifyMatching(existing, merchantId, amountMinor, normalizedCurrency);
        return new OperationResult(false, paymentId, merchantId, operation, amountMinor, normalizedCurrency);
    }

    @Transactional(readOnly = true)
    public long balance(String merchantId, String currency) {
        return repository.calculateMerchantBalance(merchantId, currency.toUpperCase());
    }

    private OperationResult recordOperation(UUID paymentId, String merchantId, long amountMinor,
                                            String currency, String operation) {
        List<LedgerEntryEntity> existing = repository.findByPaymentIdAndOperation(paymentId, operation);
        if (!existing.isEmpty()) {
            verifyMatching(existing, merchantId, amountMinor, currency);
            return new OperationResult(false, paymentId, merchantId, operation, amountMinor, currency);
        }

        Instant now = Instant.now();
        if ("CAPTURE".equals(operation)) {
            repository.save(new LedgerEntryEntity(
                    UUID.randomUUID(), paymentId, merchantId,
                    "PLATFORM_CLEARING", "DEBIT", amountMinor, currency, operation, now
            ));
            repository.save(new LedgerEntryEntity(
                    UUID.randomUUID(), paymentId, merchantId,
                    "MERCHANT", "CREDIT", amountMinor, currency, operation, now
            ));
        } else {
            repository.save(new LedgerEntryEntity(
                    UUID.randomUUID(), paymentId, merchantId,
                    "MERCHANT", "DEBIT", amountMinor, currency, operation, now
            ));
            repository.save(new LedgerEntryEntity(
                    UUID.randomUUID(), paymentId, merchantId,
                    "PLATFORM_CLEARING", "CREDIT", amountMinor, currency, operation, now
            ));
        }
        repository.flush();
        return new OperationResult(true, paymentId, merchantId, operation, amountMinor, currency);
    }

    private void verifyMatching(List<LedgerEntryEntity> existing, String merchantId, long amountMinor, String currency) {
        LedgerEntryEntity sample = existing.get(0);
        if (sample.getAmountMinor() != amountMinor
                || !sample.getCurrency().trim().equalsIgnoreCase(currency)
                || !sample.getMerchantId().equals(merchantId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Idempotency conflict: paymentId already recorded with different amount/currency/merchant");
        }
    }
}
