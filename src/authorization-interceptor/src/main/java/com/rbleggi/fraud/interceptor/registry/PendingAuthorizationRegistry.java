package com.rbleggi.fraud.interceptor.registry;

import com.rbleggi.fraud.common.event.ScoreEvent;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class PendingAuthorizationRegistry {

    private final ConcurrentHashMap<String, CompletableFuture<ScoreEvent>> pending = new ConcurrentHashMap<>();

    public CompletableFuture<ScoreEvent> register(String correlationId) {
        CompletableFuture<ScoreEvent> future = new CompletableFuture<>();
        pending.put(correlationId, future);
        return future;
    }

    public void complete(ScoreEvent scoreEvent) {
        CompletableFuture<ScoreEvent> future = pending.remove(scoreEvent.correlationId());
        if (future != null) {
            future.complete(scoreEvent);
        }
    }
}
