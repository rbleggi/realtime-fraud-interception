package com.rbleggi.fraud.common.event;

import java.time.Instant;

public record DecisionEvent(
        String correlationId,
        String accountToken,
        String decision,
        int fraudScore,
        String reason,
        Instant decidedAt
) {}
