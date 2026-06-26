package com.rbleggi.fraud.interceptor.service;

import com.rbleggi.fraud.common.event.DecisionEvent;
import com.rbleggi.fraud.common.event.ScoreEvent;
import com.rbleggi.fraud.common.event.TransactionEvent;
import com.rbleggi.fraud.interceptor.api.AuthorizationRequest;
import com.rbleggi.fraud.interceptor.api.AuthorizationResponse;
import com.rbleggi.fraud.interceptor.kafka.DecisionLogPublisher;
import com.rbleggi.fraud.interceptor.kafka.TransactionEventPublisher;
import com.rbleggi.fraud.interceptor.registry.PendingAuthorizationRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Service
public class AuthorizationService {

    private final TransactionEventPublisher publisher;
    private final PendingAuthorizationRegistry registry;
    private final DecisionLogPublisher decisionLog;
    private final long timeoutMs;
    private final String fallbackDecision;

    public AuthorizationService(
            TransactionEventPublisher publisher,
            PendingAuthorizationRegistry registry,
            DecisionLogPublisher decisionLog,
            @Value("${fraud.evaluation.timeout-ms:500}") long timeoutMs,
            @Value("${fraud.evaluation.fallback:APPROVE}") String fallbackDecision) {
        this.publisher = publisher;
        this.registry = registry;
        this.decisionLog = decisionLog;
        this.timeoutMs = timeoutMs;
        this.fallbackDecision = fallbackDecision;
    }

    public AuthorizationResponse authorize(AuthorizationRequest request) {
        String correlationId = UUID.randomUUID().toString();

        TransactionEvent event = new TransactionEvent(
                UUID.randomUUID().toString(),
                correlationId,
                Instant.now(),
                request.amount(),
                request.currency(),
                request.merchantId(),
                request.merchantCategoryCode(),
                request.transactionType(),
                request.posEntryMode(),
                request.cardPresent(),
                request.accountToken(),
                request.cardToken(),
                request.channelType(),
                request.transactionsLast1h(),
                request.transactionsLast24h(),
                request.amountLast24h()
        );

        CompletableFuture<ScoreEvent> future = registry.register(correlationId);
        publisher.publish(event);

        AuthorizationResponse response;
        try {
            ScoreEvent score = future.get(timeoutMs, TimeUnit.MILLISECONDS);
            response = new AuthorizationResponse(correlationId, score.decision(), score.score(), null);
        } catch (TimeoutException e) {
            response = new AuthorizationResponse(correlationId, fallbackDecision, -1, "EVALUATOR_TIMEOUT");
        } catch (Exception e) {
            response = new AuthorizationResponse(correlationId, fallbackDecision, -1, "EVALUATOR_ERROR");
        }

        decisionLog.log(new DecisionEvent(
                correlationId,
                request.accountToken(),
                response.decision(),
                response.fraudScore(),
                response.reason(),
                Instant.now()
        ));

        return response;
    }
}
