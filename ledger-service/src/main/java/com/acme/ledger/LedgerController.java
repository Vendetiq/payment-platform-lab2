package com.acme.ledger;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/ledger")
class LedgerController {

    private final LedgerService ledgerService;

    LedgerController(LedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    record LedgerRequest(
            @NotNull UUID paymentId,
            @NotBlank String merchantId,
            @Min(1) long amountMinor,
            @NotBlank @Size(min = 3, max = 3) String currency
    ) {}

    record BalanceResponse(long amountMinor, String currency) {}

    @PostMapping("/captures")
    ResponseEntity<LedgerService.OperationResult> capture(@Valid @RequestBody LedgerRequest req) {
        return handleIdempotent(req, "CAPTURE");
    }

    @PostMapping("/refunds")
    ResponseEntity<LedgerService.OperationResult> refund(@Valid @RequestBody LedgerRequest req) {
        return handleIdempotent(req, "REFUND");
    }

    @GetMapping("/merchants/{merchantId}/balance")
    BalanceResponse balance(@PathVariable String merchantId,
                            @RequestParam(defaultValue = "UAH") String currency) {
        String normalized = currency.toUpperCase();
        long amount = ledgerService.balance(merchantId, normalized);
        return new BalanceResponse(amount, normalized);
    }

    private ResponseEntity<LedgerService.OperationResult> handleIdempotent(LedgerRequest req, String op) {
        try {
            LedgerService.OperationResult res = "CAPTURE".equals(op)
                    ? ledgerService.recordCapture(req.paymentId(), req.merchantId(), req.amountMinor(), req.currency())
                    : ledgerService.recordRefund(req.paymentId(), req.merchantId(), req.amountMinor(), req.currency());
            HttpStatus status = res.created() ? HttpStatus.CREATED : HttpStatus.OK;
            return ResponseEntity.status(status).body(res);
        } catch (DataIntegrityViolationException raceEx) {
            LedgerService.OperationResult existing = ledgerService.resolveExisting(
                    req.paymentId(), req.merchantId(), req.amountMinor(), req.currency(), op);
            return ResponseEntity.ok(existing);
        }
    }
}
