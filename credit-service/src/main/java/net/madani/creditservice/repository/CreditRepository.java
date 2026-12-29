package net.madani.creditservice.repository;

import net.madani.creditservice.model.CreditRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;

public interface CreditRepository extends JpaRepository<CreditRequest, String> {
    List<CreditRequest> findByCustomerIdOrderBySubmittedAtDesc(String customerId);
    Optional<CreditRequest> findByReferenceAndCustomerId(String reference, String customerId);
    List<CreditRequest> findAllByOrderBySubmittedAtDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CreditRequest c where c.reference = :reference")
    Optional<CreditRequest> lockByReference(@Param("reference") String reference);
}
