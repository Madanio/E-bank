package net.madani.chatbotservice.repository;

import net.madani.chatbotservice.entities.TelegramLink;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TelegramLinkRepository extends JpaRepository<TelegramLink, String> {
    Optional<TelegramLink> findByTelegramUserId(Long telegramUserId);
}
