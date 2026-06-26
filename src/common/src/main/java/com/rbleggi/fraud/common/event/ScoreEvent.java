package com.rbleggi.fraud.common.event;

public record ScoreEvent(
        String correlationId,
        int score,
        String decision
) {}
