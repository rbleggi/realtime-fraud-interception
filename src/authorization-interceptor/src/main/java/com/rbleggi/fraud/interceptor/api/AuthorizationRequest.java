package com.rbleggi.fraud.interceptor.api;

import java.math.BigDecimal;

public record AuthorizationRequest(
        BigDecimal amount,
        String currency,
        String merchantId,
        String merchantCategoryCode,
        String transactionType,
        String posEntryMode,
        boolean cardPresent,
        String accountToken,
        String cardToken,
        String channelType,
        Integer transactionsLast1h,
        Integer transactionsLast24h,
        BigDecimal amountLast24h
) {}
