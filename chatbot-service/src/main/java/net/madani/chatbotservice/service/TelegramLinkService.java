package net.madani.chatbotservice.service;

import net.madani.chatbotservice.entities.LinkCode;
import net.madani.chatbotservice.entities.TelegramLink;
import net.madani.chatbotservice.repository.LinkCodeRepository;
import net.madani.chatbotservice.repository.TelegramLinkRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;

@Service
public class TelegramLinkService {
    static final Duration CODE_VALIDITY = Duration.ofMinutes(10);
    private static final int CODE_LENGTH = 10;
    // Sans 0, O, 1, I et L, faciles a confondre
    private static final String CODE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

    private final LinkCodeRepository codeRepository;
    private final TelegramLinkRepository linkRepository;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public TelegramLinkService(LinkCodeRepository codeRepository, TelegramLinkRepository linkRepository, Clock clock) {
        this.codeRepository = codeRepository;
        this.linkRepository = linkRepository;
        this.clock = clock;
    }

    public record NewCode(String code, Instant expiresAt) {
    }

    @Transactional
    public NewCode createCode(String keycloakId) {
        StringBuilder code = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            code.append(CODE_ALPHABET.charAt(random.nextInt(CODE_ALPHABET.length())));
        }
        Instant expiresAt = clock.instant().plus(CODE_VALIDITY);
        codeRepository.save(new LinkCode(keycloakId, hash(code.toString()), expiresAt));
        return new NewCode(code.toString(), expiresAt);
    }

    // Appele par le bot, jamais par une API : telegramUserId doit venir de Telegram, pas d'une requete
    @Transactional
    public LinkResult link(String code, long telegramUserId, String telegramName) {
        String codeHash = hash(code.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT));
        Optional<LinkCode> pending = codeRepository.findByCodeHash(codeHash)
                .filter(c -> clock.instant().isBefore(c.getExpiresAt()));
        if (pending.isEmpty()) {
            return LinkResult.INVALID_CODE;
        }
        String keycloakId = pending.get().getKeycloakId();
        if (findKeycloakId(telegramUserId).filter(owner -> !owner.equals(keycloakId)).isPresent()) {
            return LinkResult.TELEGRAM_ALREADY_LINKED;
        }
        if (codeRepository.consume(codeHash) == 0) {
            return LinkResult.INVALID_CODE;
        }
        linkRepository.save(new TelegramLink(keycloakId, telegramUserId, telegramName, clock.instant()));
        return LinkResult.LINKED;
    }

    // Identite E-Bank derriere un message Telegram
    public Optional<String> findKeycloakId(long telegramUserId) {
        return linkRepository.findByTelegramUserId(telegramUserId).map(TelegramLink::getKeycloakId);
    }

    public Optional<TelegramLink> findLink(String keycloakId) {
        return linkRepository.findById(keycloakId);
    }

    // Annule aussi un code en attente, sinon il pourrait recreer l'association
    @Transactional
    public void unlink(String keycloakId) {
        codeRepository.deleteById(keycloakId);
        linkRepository.deleteById(keycloakId);
    }

    static String hash(String code) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(code.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
