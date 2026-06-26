package com.rbleggi.fraud.adapter.client;

import com.rbleggi.fraud.common.event.TransactionEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.HashMap;
import java.util.Map;

@Component
@ConditionalOnProperty(name = "fraud.ml-scoring.enabled", havingValue = "true")
public class MlScoringClient {

    private final RestClient restClient;

    public MlScoringClient(@Value("${fraud.ml-scoring.url}") String mlUrl) {
        this.restClient = RestClient.builder().baseUrl(mlUrl).build();
    }

    public int score(TransactionEvent event, Map<String, Object> features) {
        Map<String, Object> payload = new HashMap<>(features);
        payload.put("correlationId", event.correlationId());
        payload.put("amount", event.amount());
        payload.put("accountToken", event.accountToken());
        payload.put("channelType", event.channelType());
        payload.put("cardPresent", event.cardPresent());

        Integer score = restClient.post()
                .uri("/predict")
                .body(payload)
                .retrieve()
                .body(Integer.class);

        return score != null ? score : 0;
    }
}
