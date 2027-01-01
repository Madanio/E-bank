package net.madani.ebankservice.repository;

import net.madani.ebankservice.entities.Operation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface OperationRepository extends JpaRepository<Operation, String> {
    // Debut inclus, fin exclue
    List<Operation> findByAccountIdAndDateGreaterThanEqualAndDateLessThanOrderByDate(
            String accountId, Instant from, Instant to);
}
