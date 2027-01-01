package net.madani.ebankservice.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.madani.ebankservice.entities.Operation;
import net.madani.ebankservice.entities.OperationType;
import org.apache.kafka.clients.admin.NewTopic;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.math.BigDecimal;
import java.time.Instant;

@Component
public class OperationPublisher {
    public static final String TOPIC = "ebank.operations";
    private static final Logger LOG = LoggerFactory.getLogger(OperationPublisher.class);

    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper objectMapper;

    public OperationPublisher(KafkaTemplate<String, String> kafka, ObjectMapper objectMapper) {
        this.kafka = kafka;
        this.objectMapper = objectMapper;
    }

    public record OperationEvent(String operationId, String accountId, OperationType type,
                                 BigDecimal amount, Instant date) {
    }

    @Bean
    NewTopic operationsTopic() {
        return TopicBuilder.name(TOPIC).partitions(1).replicas(1).build();
    }

    // Apres le commit : une operation annulee n'est jamais publiee.
    // Limite : si Kafka est arrete, l'evenement est perdu (il faudrait une table "outbox").
    @TransactionalEventListener
    public void publish(Operation operation) {
        try {
            String json = objectMapper.writeValueAsString(new OperationEvent(operation.getId(),
                    operation.getAccountId(), operation.getType(), operation.getAmount(), operation.getDate()));
            kafka.send(TOPIC, operation.getAccountId(), json).whenComplete((result, error) -> {
                if (error != null) {
                    LOG.error("Operation {} non publiee", operation.getId(), error);
                }
            });
        } catch (JsonProcessingException | RuntimeException e) {
            // L'operation est deja enregistree : l'appel ne doit pas echouer
            LOG.error("Operation {} non publiee", operation.getId(), e);
        }
    }
}
