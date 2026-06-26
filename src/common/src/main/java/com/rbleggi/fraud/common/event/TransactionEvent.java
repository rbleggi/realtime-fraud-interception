package com.rbleggi.fraud.common.event;

import java.math.BigDecimal;
import java.time.Instant;

public record TransactionEvent(
        String eventId,
        String correlationId,
        Instant eventTimestamp,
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
