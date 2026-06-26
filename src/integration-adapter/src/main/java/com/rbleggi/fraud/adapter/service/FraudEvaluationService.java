package com.rbleggi.fraud.adapter.service;

import com.rbleggi.fraud.adapter.cache.FeatureCacheService;
import com.rbleggi.fraud.adapter.client.FraudRulesClient;
import com.rbleggi.fraud.adapter.client.FraudRulesResponse;
import com.rbleggi.fraud.adapter.client.MlScoringClient;
import com.rbleggi.fraud.common.event.ScoreEvent;
import com.rbleggi.fraud.common.event.TransactionEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Optional;

@Service
public class FraudEvaluationService {

    private final FeatureCacheService featureCache;
    private final FraudRulesClient rulesClient;
    private final Optional<MlScoringClient> mlClient;
    private final int declineThreshold;

    public FraudEvaluationService(
            FeatureCacheService featureCache,
            FraudRulesClient rulesClient,
            Optional<MlScoringClient> mlClient,
            @Value("${fraud.rules-engine.decline-threshold:75}") int declineThreshold) {
        this.featureCache = featureCache;
        this.rulesClient = rulesClient;
        this.mlClient = mlClient;
        this.declineThreshold = declineThreshold;
    }

    public ScoreEvent evaluate(TransactionEvent event) {
        Map<String, Object> features = featureCache.getFeatures(event.accountToken());

        FraudRulesResponse rulesResponse = rulesClient.score(event, features);

        int finalScore = mlClient
                .map(ml -> average(rulesResponse.score(), ml.score(event, features)))
                .orElse(rulesResponse.score());

        String decision = finalScore >= declineThreshold ? "DECLINE" : "APPROVE";
        return new ScoreEvent(event.correlationId(), finalScore, decision);
    }

    private int average(int a, int b) {
        return (a + b) / 2;
    }
}
