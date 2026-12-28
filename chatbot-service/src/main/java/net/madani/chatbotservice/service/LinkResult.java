package net.madani.chatbotservice.service;

public enum LinkResult {
    LINKED,
    // Code inconnu, expire ou deja utilise
    INVALID_CODE,
    // Ce compte Telegram est deja associe a un autre utilisateur E-Bank
    TELEGRAM_ALREADY_LINKED
}
