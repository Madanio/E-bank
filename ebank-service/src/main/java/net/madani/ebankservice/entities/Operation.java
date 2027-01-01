package net.madani.ebankservice.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

// Une operation enregistree ne change plus : pas de setter
@Entity
@Table(name = "operations", indexes = @Index(columnList = "accountId, date"))
@Getter
@NoArgsConstructor @AllArgsConstructor @Builder
public class Operation {
    @Id
    private String id;
    @Column(nullable = false)
    private String accountId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OperationType type;
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;
    // Solde du compte juste apres l'operation : donne les soldes d'ouverture et de cloture des releves
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balanceAfter;
    @Column(nullable = false)
    private Instant date;
}
