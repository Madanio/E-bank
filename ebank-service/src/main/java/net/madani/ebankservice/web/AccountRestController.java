package net.madani.ebankservice.web;

import net.madani.ebankservice.entities.BankAccount;
import net.madani.ebankservice.service.EBankService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class AccountRestController {
    private final EBankService eBankService;

    public AccountRestController(EBankService eBankService) {
        this.eBankService = eBankService;
    }

    // Conseiller : tous les comptes. Client : les siens uniquement.
    @GetMapping("/accounts")
    @PreAuthorize("hasAnyRole('CLIENT', 'CONSEILLER')")
    public List<BankAccount> getBankAccounts(Authentication authentication) {
        return isConseiller(authentication)
                ? eBankService.getAllBankAccounts()
                : eBankService.getCurrentCustomerAccounts();
    }

    @GetMapping("/accounts/{id}")
    @PreAuthorize("hasAnyRole('CLIENT', 'CONSEILLER')")
    public BankAccount getBankAccountById(@PathVariable String id, Authentication authentication) {
        return isConseiller(authentication)
                ? eBankService.getBankAccountById(id)
                : eBankService.getCurrentCustomerAccountById(id);
    }

    private static boolean isConseiller(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_CONSEILLER".equals(authority.getAuthority()));
    }

    @PostMapping("/accounts")
    @PreAuthorize("hasRole('CONSEILLER')")
    public BankAccount saveBankAccount(@RequestBody BankAccount bankAccount) {
        return eBankService.saveBankAccount(bankAccount);
    }
}
