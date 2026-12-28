package net.madani.chatbotservice.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

// Un seul code en attente par utilisateur : en demander un nouveau annule le precedent
@Entity
@Getter
@NoArgsConstructor @AllArgsConstructor
public class LinkCode {
    @Id
    private String keycloakId;
    // Empreinte SHA-256 : le code lui-meme n'est jamais stocke
    @Column(nullable = false, unique = true)
    private String codeHash;
    @Column(nullable = false)
    private Instant expiresAt;
}
