package net.madani.ebankservice.web;

import net.madani.ebankservice.entities.Operation;
import net.madani.ebankservice.entities.OperationType;
import net.madani.ebankservice.service.EBankService;
import net.madani.ebankservice.service.OperationService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

@RestController
@RequestMapping("/operations")
public class OperationRestController {
    private final OperationService operationService;
    private final EBankService eBankService;

    public OperationRestController(OperationService operationService, EBankService eBankService) {
        this.operationService = operationService;
        this.eBankService = eBankService;
    }

    // La date et le solde sont fixes par le serveur
    public record NewOperation(String accountId, OperationType type, BigDecimal amount) {
    }

    @PostMapping
    @PreAuthorize("hasRole('CONSEILLER')")
    public Operation record(@RequestBody NewOperation request) {
        return operationService.record(request.accountId(), request.type(), request.amount());
    }

    // ?accountId=...&month=2027-01. Un client ne lit que les operations de ses comptes.
    @GetMapping
    @PreAuthorize("hasAnyRole('CLIENT', 'CONSEILLER')")
    public List<Operation> findByMonth(@RequestParam String accountId,
                                       @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
                                       Authentication authentication) {
        boolean conseiller = authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_CONSEILLER".equals(authority.getAuthority()));
        if (!conseiller) {
            // Refuse (403) le compte d'un autre client
            eBankService.getCurrentCustomerAccountById(accountId);
        }
        return operationService.findByMonth(accountId, month);
    }
}
