package net.madani.chatbotservice.repository;

import net.madani.chatbotservice.entities.LinkCode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface LinkCodeRepository extends JpaRepository<LinkCode, String> {
    Optional<LinkCode> findByCodeHash(String codeHash);

    // Renvoie 0 si le code vient d'etre utilise par une autre requete
    @Modifying
    @Query("delete from LinkCode c where c.codeHash = :codeHash")
    int consume(String codeHash);
}
