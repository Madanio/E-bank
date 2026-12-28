package net.madani.chatbotservice.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

// Un utilisateur a un seul compte Telegram, et un compte Telegram designe un seul utilisateur
@Entity
@Getter
@NoArgsConstructor @AllArgsConstructor
public class TelegramLink {
    // Claim "sub" du jeton Keycloak
    @Id
    private String keycloakId;
    // Identifiant numerique fourni par Telegram, contrairement au nom qui peut changer
    @Column(nullable = false, unique = true)
    private Long telegramUserId;
    private String telegramName;
    @Column(nullable = false)
    private Instant linkedAt;
}
