package net.madani.ebankservice.service;

import net.madani.ebankservice.entities.BankAccount;
import net.madani.ebankservice.entities.Operation;
import net.madani.ebankservice.entities.OperationType;
import net.madani.ebankservice.repository.BankAccountRepository;
import net.madani.ebankservice.repository.OperationRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
public class OperationService {
    // Les mois sont ceux de la banque, pas ceux du serveur
    public static final ZoneId BANK_ZONE = ZoneId.of("Africa/Casablanca");

    private final BankAccountRepository accountRepository;
    private final OperationRepository operationRepository;
    private final ApplicationEventPublisher events;

    public OperationService(BankAccountRepository accountRepository, OperationRepository operationRepository,
                            ApplicationEventPublisher events) {
        this.accountRepository = accountRepository;
        this.operationRepository = operationRepository;
        this.events = events;
    }

    @Transactional
    public Operation record(String accountId, OperationType type, BigDecimal amount) {
        if (accountId == null || type == null) {
            throw badRequest("accountId and type are required");
        }
        if (amount == null || amount.signum() <= 0 || amount.stripTrailingZeros().scale() > 2
                || amount.precision() - amount.scale() > 12) {
            throw badRequest("amount must be positive, with at most 2 decimals");
        }
        BankAccount account = accountRepository.findForUpdate(accountId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found"));
        BigDecimal balance = type == OperationType.CREDIT
                ? account.getBalance().add(amount)
                : account.getBalance().subtract(amount);
        if (balance.signum() < 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Insufficient balance");
        }
        account.setBalance(balance);
        Operation operation = operationRepository.save(Operation.builder()
                .id(UUID.randomUUID().toString())
                .accountId(accountId)
                .type(type)
                .amount(amount.setScale(2))
                .balanceAfter(balance)
                .date(Instant.now().truncatedTo(ChronoUnit.MILLIS))
                .build());
        // Publie vers Kafka seulement si la transaction est validee
        events.publishEvent(operation);
        return operation;
    }

    public List<Operation> findByMonth(String accountId, YearMonth month) {
        return operationRepository.findByAccountIdAndDateGreaterThanEqualAndDateLessThanOrderByDate(
                accountId, start(month), start(month.plusMonths(1)));
    }

    private static Instant start(YearMonth month) {
        return month.atDay(1).atStartOfDay(BANK_ZONE).toInstant();
    }

    private static ResponseStatusException badRequest(String reason) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
    }
}
