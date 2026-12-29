package net.madani.creditservice.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "credit_requests", indexes = {
    @Index(name = "idx_credit_customer", columnList = "customer_id"),
    @Index(name = "idx_credit_submitted", columnList = "submitted_at")
})
public class CreditRequest {
    @Id
    @Column(length = 40, nullable = false, updatable = false)
    private String reference;
    @Column(name = "customer_id", nullable = false, updatable = false, length = 255)
    private String customerId;
    @Column(nullable = false, precision = 15, scale = 2, updatable = false)
    private BigDecimal amount;
    @Column(nullable = false, updatable = false)
    private int durationMonths;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private CreditChannel channel;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CreditStatus status;
    @Column(length = 1000)
    private String reason;
    @Column(name = "submitted_at", nullable = false, updatable = false)
    private Instant submittedAt;
    private Instant decidedAt;
    @Version
    private long version;

    protected CreditRequest() {}

    public CreditRequest(String customerId, BigDecimal amount, int durationMonths, CreditChannel channel, Instant submittedAt) {
        this.reference = "CR-" + UUID.randomUUID();
        this.customerId = customerId;
        this.amount = amount;
        this.durationMonths = durationMonths;
        this.channel = channel;
        this.status = CreditStatus.EN_ATTENTE;
        this.submittedAt = submittedAt;
    }

    public void decide(CreditStatus decision, String reason, Instant at) {
        if (status != CreditStatus.EN_ATTENTE) throw new IllegalStateException("Demande déjà traitée");
        if (decision != CreditStatus.ACCEPTEE && decision != CreditStatus.REFUSEE)
            throw new IllegalArgumentException("Décision invalide");
        if (reason == null || reason.isBlank() || reason.length() > 1000)
            throw new IllegalArgumentException("Motif obligatoire (1000 caractères maximum)");
        this.status = decision;
        this.reason = reason.strip();
        this.decidedAt = at;
    }

    public String getReference() { return reference; }
    public String getCustomerId() { return customerId; }
    public BigDecimal getAmount() { return amount; }
    public int getDurationMonths() { return durationMonths; }
    public CreditChannel getChannel() { return channel; }
    public CreditStatus getStatus() { return status; }
    public String getReason() { return reason; }
    public Instant getSubmittedAt() { return submittedAt; }
    public Instant getDecidedAt() { return decidedAt; }
}
