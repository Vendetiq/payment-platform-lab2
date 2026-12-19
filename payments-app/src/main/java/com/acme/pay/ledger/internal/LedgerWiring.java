package com.acme.pay.ledger.internal;

import com.acme.pay.ledger.LedgerApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
class LedgerWiring {

    @Bean
    @ConditionalOnProperty(name = "ledger.mode", havingValue = "local", matchIfMissing = true)
    LedgerApi localLedger(LedgerEntryRepository repository) {
        return new LedgerService(repository);
    }

    @Bean
    @ConditionalOnProperty(name = "ledger.mode", havingValue = "remote")
    LedgerApi remoteLedger(RestClient.Builder http,
                           @Value("${ledger.base-url:http://localhost:8082}") String baseUrl) {
        return new HttpLedgerClient(http.baseUrl(baseUrl).build());
    }
}
