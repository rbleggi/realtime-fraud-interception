package com.rbleggi.fraud.adapter.client;

import com.rbleggi.fraud.common.event.TransactionEvent;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.HashMap;
import java.util.Map;

@Component
public class FraudRulesClient {

    private final RestClient restClient;

    public FraudRulesClient(@Value("${fraud.rules-engine.url}") String rulesEngineUrl) {
        this.restClient = RestClient.builder().baseUrl(rulesEngineUrl).build();
    }

    @CircuitBreaker(name = "fraudRulesEngine", fallbackMethod = "fallbackScore")
    public FraudRulesResponse score(TransactionEvent event, Map<String, Object> features) {
        Map<String, Object> payload = new HashMap<>(features);
        payload.put("correlationId", event.correlationId());
        payload.put("amount", event.amount());
        payload.put("currency", event.currency());
        payload.put("merchantId", event.merchantId());
        payload.put("merchantCategoryCode", event.merchantCategoryCode());
        payload.put("transactionType", event.transactionType());
        payload.put("cardPresent", event.cardPresent());
        payload.put("accountToken", event.accountToken());
        payload.put("channelType", event.channelType());

        FraudRulesResponse response = restClient.post()
                .uri("/score")
                .body(payload)
                .retrieve()
                .body(FraudRulesResponse.class);

        return response != null ? response : new FraudRulesResponse(0);
    }

    private FraudRulesResponse fallbackScore(TransactionEvent event, Map<String, Object> features, Throwable t) {
        return new FraudRulesResponse(0);
    }
}
