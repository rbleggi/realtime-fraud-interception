package com.rbleggi.fraud.adapter.service;

import com.rbleggi.fraud.adapter.cache.FeatureCacheService;
import com.rbleggi.fraud.adapter.client.FraudRulesClient;
import com.rbleggi.fraud.adapter.client.FraudRulesResponse;
import com.rbleggi.fraud.common.event.ScoreEvent;
import com.rbleggi.fraud.common.event.TransactionEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FraudEvaluationServiceTest {

    @Mock
    private FeatureCacheService featureCache;

    @Mock
    private FraudRulesClient rulesClient;

    private FraudEvaluationService service;

    @BeforeEach
    void setUp() {
        service = new FraudEvaluationService(featureCache, rulesClient, Optional.empty(), 75);
        when(featureCache.getFeatures(any())).thenReturn(Map.of());
    }

    @Test
    void evaluate_whenScoreBelowThreshold_returnsApprove() {
        when(rulesClient.score(any(), any())).thenReturn(new FraudRulesResponse(40));

        ScoreEvent result = service.evaluate(buildEvent());

        assertThat(result.decision()).isEqualTo("APPROVE");
        assertThat(result.score()).isEqualTo(40);
    }

    @Test
    void evaluate_whenScoreAboveThreshold_returnsDecline() {
        when(rulesClient.score(any(), any())).thenReturn(new FraudRulesResponse(80));

        ScoreEvent result = service.evaluate(buildEvent());

        assertThat(result.decision()).isEqualTo("DECLINE");
        assertThat(result.score()).isEqualTo(80);
    }

    @Test
    void evaluate_whenMlEnabled_averagesScores() {
        var mlClient = org.mockito.Mockito.mock(
                com.rbleggi.fraud.adapter.client.MlScoringClient.class);
        when(mlClient.score(any(), any())).thenReturn(90);
        when(rulesClient.score(any(), any())).thenReturn(new FraudRulesResponse(60));

        service = new FraudEvaluationService(featureCache, rulesClient, Optional.of(mlClient), 75);

        ScoreEvent result = service.evaluate(buildEvent());

        assertThat(result.score()).isEqualTo(75);
        assertThat(result.decision()).isEqualTo("DECLINE");
    }

    private TransactionEvent buildEvent() {
        return new TransactionEvent(
                UUID.randomUUID().toString(),
                UUID.randomUUID().toString(),
                Instant.now(),
                new BigDecimal("250.00"),
                "USD",
                "MERCH-001",
                "5411",
                "purchase",
                "chip",
                true,
                "tok_acct_001",
                "tok_card_001",
                "card_present",
                2, 7,
                new BigDecimal("430.00")
        );
    }
}
