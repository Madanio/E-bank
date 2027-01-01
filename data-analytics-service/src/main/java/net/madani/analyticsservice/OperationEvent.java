package net.madani.analyticsservice;

import java.math.BigDecimal;
import java.time.Instant;

// Contenu du topic ebank.operations, publie par ebank-service
public record OperationEvent(String operationId, String accountId, String type, BigDecimal amount, Instant date) {

    boolean complete() {
        return accountId != null && amount != null && date != null
                && ("DEBIT".equals(type) || "CREDIT".equals(type));
    }
}
