package net.madani.creditservice.service;

import net.madani.creditservice.model.*;
import net.madani.creditservice.repository.CreditRepository;
import net.madani.creditservice.web.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.server.ResponseStatusException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
@Validated
public class CreditService {
    private final CreditRepository repository;
    private final Clock clock;

    public CreditService(CreditRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public CreditView submit(@NotBlank @Size(max = 255) String verifiedCustomerId,
                             @NotNull @Valid CreditSubmission submission, @NotNull CreditChannel channel) {
        return CreditView.from(repository.save(new CreditRequest(verifiedCustomerId, submission.amount(),
            submission.durationMonths(), channel, clock.instant())));
    }

    @Transactional(readOnly = true)
    public List<CreditView> ownRequests(String customerId) {
        return repository.findByCustomerIdOrderBySubmittedAtDesc(customerId).stream().map(CreditView::from).toList();
    }

    @Transactional(readOnly = true)
    public CreditView ownRequest(String customerId, String reference) {
        return repository.findByReferenceAndCustomerId(reference, customerId)
            .map(CreditView::from).orElseThrow(CreditService::notFound);
    }

    @Transactional(readOnly = true)
    public List<CreditView> allRequests(Instant from, Instant to) {
        if (from != null && to != null && !from.isBefore(to))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La période est invalide");
        return repository.findAllByOrderBySubmittedAtDesc().stream()
            .filter(c -> from == null || !c.getSubmittedAt().isBefore(from))
            .filter(c -> to == null || c.getSubmittedAt().isBefore(to))
            .map(CreditView::from).toList();
    }

    @Transactional(readOnly = true)
    public CreditView getRequest(String reference) {
        return repository.findById(reference).map(CreditView::from).orElseThrow(CreditService::notFound);
    }

    @Transactional
    public CreditView decide(String reference, @NotNull @Valid CreditDecision decision) {
        if (decision.status() == CreditStatus.EN_ATTENTE)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Décision invalide");
        CreditRequest request = repository.lockByReference(reference).orElseThrow(CreditService::notFound);
        if (request.getStatus() != CreditStatus.EN_ATTENTE)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Demande déjà traitée");
        request.decide(decision.status(), decision.reason(), clock.instant());
        return CreditView.from(repository.saveAndFlush(request));
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Demande introuvable");
    }
}
