package com.rbleggi.fraud.interceptor.service;

import com.rbleggi.fraud.common.event.ScoreEvent;
import com.rbleggi.fraud.interceptor.api.AuthorizationRequest;
import com.rbleggi.fraud.interceptor.api.AuthorizationResponse;
import com.rbleggi.fraud.interceptor.kafka.DecisionLogPublisher;
import com.rbleggi.fraud.interceptor.kafka.TransactionEventPublisher;
import com.rbleggi.fraud.interceptor.registry.PendingAuthorizationRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthorizationServiceTest {

    @Mock
    private TransactionEventPublisher publisher;

    @Mock
    private PendingAuthorizationRegistry registry;

    @Mock
    private DecisionLogPublisher decisionLog;

    private AuthorizationService service;

    @BeforeEach
    void setUp() {
        service = new AuthorizationService(publisher, registry, decisionLog, 500L, "APPROVE");
    }

    @Test
    void authorize_whenScoreBelowThreshold_returnsApproved() {
        CompletableFuture<ScoreEvent> future = new CompletableFuture<>();
        when(registry.register(anyString())).thenReturn(future);
        doAnswer(inv -> { future.complete(new ScoreEvent("any-id", 30, "APPROVE")); return null; })
                .when(publisher).publish(any());

        AuthorizationResponse response = service.authorize(buildRequest());

        assertThat(response.decision()).isEqualTo("APPROVE");
        assertThat(response.fraudScore()).isEqualTo(30);
    }

    @Test
    void authorize_whenScoreAboveThreshold_returnsDeclined() {
        CompletableFuture<ScoreEvent> future = new CompletableFuture<>();
        when(registry.register(anyString())).thenReturn(future);
        doAnswer(inv -> { future.complete(new ScoreEvent("any-id", 85, "DECLINE")); return null; })
                .when(publisher).publish(any());

        AuthorizationResponse response = service.authorize(buildRequest());

        assertThat(response.decision()).isEqualTo("DECLINE");
        assertThat(response.fraudScore()).isEqualTo(85);
    }

    @Test
    void authorize_whenEvaluatorTimesOut_returnsFallback() {
        service = new AuthorizationService(publisher, registry, decisionLog, 50L, "APPROVE");
        when(registry.register(anyString())).thenReturn(new CompletableFuture<>());

        AuthorizationResponse response = service.authorize(buildRequest());

        assertThat(response.decision()).isEqualTo("APPROVE");
        assertThat(response.reason()).isEqualTo("EVALUATOR_TIMEOUT");
        assertThat(response.fraudScore()).isEqualTo(-1);
    }

    private AuthorizationRequest buildRequest() {
        return new AuthorizationRequest(
                new BigDecimal("127.50"), "USD", "MERCH-001", "5732",
                "purchase", "chip", true,
                "tok_acct_001", "tok_card_001", "card_present",
                1, 3, new BigDecimal("289.75")
        );
    }
}
