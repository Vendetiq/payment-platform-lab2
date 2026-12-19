package com.acme.pay.ledger.internal;

import com.acme.pay.ledger.LedgerApi;
import com.acme.pay.shared.MerchantId;
import com.acme.pay.shared.Money;
import com.acme.pay.shared.PaymentId;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.util.UUID;

class HttpLedgerClient implements LedgerApi {

    private final RestClient http;

    HttpLedgerClient(RestClient http) {
        this.http = http;
    }

    record LedgerEntryRequest(UUID paymentId, String merchantId, long amountMinor, String currency) {}
    record BalanceDto(long amountMinor, String currency) {}

    @Override
    public void recordCapture(PaymentId paymentId, MerchantId merchantId, Money amount) {
        http.post()
                .uri("/ledger/captures")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new LedgerEntryRequest(paymentId.value(), merchantId.value(), amount.amountMinor(), amount.currency()))
                .retrieve()
                .toBodilessEntity();
    }

    @Override
    public void recordRefund(PaymentId paymentId, MerchantId merchantId, Money amount) {
        http.post()
                .uri("/ledger/refunds")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new LedgerEntryRequest(paymentId.value(), merchantId.value(), amount.amountMinor(), amount.currency()))
                .retrieve()
                .toBodilessEntity();
    }

    @Override
    public Money balance(MerchantId merchantId, String currency) {
        String normalized = currency.toUpperCase();
        BalanceDto dto = http.get()
                .uri("/ledger/merchants/{merchantId}/balance?currency={currency}", merchantId.value(), normalized)
                .retrieve()
                .body(BalanceDto.class);
        if (dto == null) {
            return Money.zero(normalized);
        }
        return new Money(dto.amountMinor(), dto.currency());
    }
}
