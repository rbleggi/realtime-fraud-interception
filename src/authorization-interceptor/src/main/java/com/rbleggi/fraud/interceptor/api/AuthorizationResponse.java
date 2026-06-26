package com.rbleggi.fraud.interceptor.api;

public record AuthorizationResponse(
        String authorizationRequestId,
        String decision,
        int fraudScore,
        String reason
) {}
