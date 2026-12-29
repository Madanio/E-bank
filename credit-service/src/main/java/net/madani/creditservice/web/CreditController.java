package net.madani.creditservice.web;

import jakarta.validation.Valid;
import net.madani.creditservice.model.CreditChannel;
import net.madani.creditservice.service.CreditService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/credits")
public class CreditController {
    private final CreditService credits;

    public CreditController(CreditService credits) { this.credits = credits; }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('CLIENT')")
    public CreditView submit(Authentication authentication, @Valid @RequestBody CreditSubmission submission) {
        return credits.submit(authentication.getName(), submission, CreditChannel.ANGULAR);
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('CLIENT')")
    public List<CreditView> mine(Authentication authentication) {
        return credits.ownRequests(authentication.getName());
    }

    @GetMapping("/me/{reference}")
    @PreAuthorize("hasRole('CLIENT')")
    public CreditView mine(Authentication authentication, @PathVariable String reference) {
        return credits.ownRequest(authentication.getName(), reference);
    }

    @GetMapping
    @PreAuthorize("hasRole('CONSEILLER')")
    public List<CreditView> all() { return credits.allRequests(); }

    @GetMapping("/{reference}")
    @PreAuthorize("hasAnyRole('CLIENT','CONSEILLER')")
    public CreditView details(Authentication authentication, @PathVariable String reference) {
        return authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_CONSEILLER"))
            ? credits.getRequest(reference) : credits.ownRequest(authentication.getName(), reference);
    }
}
