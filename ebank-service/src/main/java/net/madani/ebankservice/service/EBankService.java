package net.madani.ebankservice.service;

import feign.FeignException;
import net.madani.ebankservice.entities.BankAccount;
import net.madani.ebankservice.feign.CustomerRestClient;
import net.madani.ebankservice.model.Customer;
import net.madani.ebankservice.repository.BankAccountRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.Date;
import java.util.List;
import java.util.UUID;

@Service
public class EBankService {
    private final BankAccountRepository accountRepository;
    private final CustomerRestClient customerRestClient;

    public EBankService(BankAccountRepository accountRepository, CustomerRestClient customerRestClient) {
        this.accountRepository = accountRepository;
        this.customerRestClient = customerRestClient;
    }

    public List<BankAccount> getAllBankAccounts() {
        return accountRepository.findAll();
    }

    public BankAccount getBankAccountById(String id) {
        BankAccount bankAccount = findAccount(id);
        bankAccount.setCustomer(customerRestClient.getCustomerById(bankAccount.getCustomerId()));
        return bankAccount;
    }

    public List<BankAccount> getCurrentCustomerAccounts() {
        return accountRepository.findByCustomerId(currentCustomer().getId());
    }

    public BankAccount getCurrentCustomerAccountById(String id) {
        BankAccount bankAccount = findAccount(id);
        Customer customer = currentCustomer();
        if (!customer.getId().equals(bankAccount.getCustomerId())) {
            throw new AccessDeniedException("Account belongs to another customer");
        }
        bankAccount.setCustomer(customer);
        return bankAccount;
    }

    private BankAccount findAccount(String id) {
        return accountRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found"));
    }

    private Customer currentCustomer() {
        try {
            return customerRestClient.getCurrentCustomer();
        } catch (FeignException.NotFound e) {
            throw new AccessDeniedException("No E-Bank customer linked to this user");
        }
    }

    public BankAccount saveBankAccount(BankAccount bankAccount) {
        // Entre micro-services, l'integrite referentielle est verifiee dans le code
        if (bankAccount.getCustomerId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "customerId is required");
        }
        // Forme negative pour refuser aussi NaN
        if (!(bankAccount.getBalance() >= 0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "balance must not be negative");
        }
        try {
            customerRestClient.getCustomerById(bankAccount.getCustomerId());
        } catch (FeignException.NotFound e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Customer not found");
        }
        bankAccount.setId(UUID.randomUUID().toString());
        bankAccount.setCreatedAt(new Date());
        return accountRepository.save(bankAccount);
    }
}
