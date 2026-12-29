package net.madani.creditservice.repository;

import net.madani.creditservice.model.CreditRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface CreditRepository extends JpaRepository<CreditRequest, String> {
    List<CreditRequest> findByCustomerIdOrderBySubmittedAtDesc(String customerId);
    Optional<CreditRequest> findByReferenceAndCustomerId(String reference, String customerId);
    List<CreditRequest> findAllByOrderBySubmittedAtDesc();
}
