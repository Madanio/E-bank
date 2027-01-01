package net.madani.chatbotservice.web;

import net.madani.chatbotservice.service.TelegramLinkService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

// L'identite vient toujours du jeton : aucune route ne prend d'identifiant de client
@RestController
@RequestMapping("/telegram/link")
@PreAuthorize("hasRole('CLIENT')")
public class TelegramLinkRestController {
    private final TelegramLinkService linkService;

    public TelegramLinkRestController(TelegramLinkService linkService) {
        this.linkService = linkService;
    }

    public record LinkStatus(boolean linked, String telegramName, Instant linkedAt) {
    }

    @GetMapping
    public LinkStatus getStatus(Authentication authentication) {
        return linkService.findLink(authentication.getName())
                .map(link -> new LinkStatus(true, link.getTelegramName(), link.getLinkedAt()))
                .orElse(new LinkStatus(false, null, null));
    }

    @PostMapping("/code")
    public TelegramLinkService.NewCode createCode(Authentication authentication) {
        return linkService.createCode(authentication.getName());
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlink(Authentication authentication) {
        linkService.unlink(authentication.getName());
    }
}
