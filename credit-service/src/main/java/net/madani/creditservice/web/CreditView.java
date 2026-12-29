package net.madani.creditservice.web;

import net.madani.creditservice.model.*;
import java.math.BigDecimal;
import java.time.Instant;

public record CreditView(String reference, String customerId, BigDecimal amount, int durationMonths,
                         CreditChannel channel, CreditStatus status, String reason,
                         Instant submittedAt, Instant decidedAt) {
    public static CreditView from(CreditRequest request) {
        return new CreditView(request.getReference(), request.getCustomerId(), request.getAmount(),
            request.getDurationMonths(), request.getChannel(), request.getStatus(), request.getReason(),
            request.getSubmittedAt(), request.getDecidedAt());
    }
}
