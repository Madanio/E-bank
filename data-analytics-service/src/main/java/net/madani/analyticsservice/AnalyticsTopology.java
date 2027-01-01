package net.madani.analyticsservice;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.serialization.Serdes;
import org.apache.kafka.streams.KeyValue;
import org.apache.kafka.streams.StreamsBuilder;
import org.apache.kafka.streams.kstream.Consumed;
import org.apache.kafka.streams.kstream.Grouped;
import org.apache.kafka.streams.kstream.Materialized;
import org.apache.kafka.streams.state.Stores;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.support.serializer.JsonSerde;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;

@Configuration
public class AnalyticsTopology {
    static final String TOPIC = "ebank.operations";
    static final String STORE = "operation-totals";
    private static final ZoneId BANK_ZONE = ZoneId.of("Africa/Casablanca");
    private static final Logger LOG = LoggerFactory.getLogger(AnalyticsTopology.class);

    // Le topic doit exister avant le demarrage de Kafka Streams
    @Bean
    NewTopic operationsTopic() {
        return TopicBuilder.name(TOPIC).partitions(1).replicas(1).build();
    }

    // Cle du magasin : "DAY|2027-01-01|compte" ou "MONTH|2027-01|compte"
    static void build(StreamsBuilder builder, ObjectMapper objectMapper) {
        JsonSerde<OperationEvent> events = new JsonSerde<>(OperationEvent.class, objectMapper);
        JsonSerde<Totals> totals = new JsonSerde<>(Totals.class, objectMapper);

        builder.stream(TOPIC, Consumed.with(Serdes.String(), Serdes.String()))
                .flatMap((key, json) -> split(json, objectMapper))
                .groupByKey(Grouped.with(Serdes.String(), events))
                .aggregate(Totals::empty,
                        (key, operation, total) -> total.add(operation.accountId(), key.split("\\|")[1], operation),
                        Materialized.<String, Totals>as(Stores.inMemoryKeyValueStore(STORE))
                                .withKeySerde(Serdes.String())
                                .withValueSerde(totals));
    }

    // Chaque operation compte dans son jour et dans son mois. Un message illisible est ignore.
    private static List<KeyValue<String, OperationEvent>> split(String json, ObjectMapper objectMapper) {
        try {
            OperationEvent operation = objectMapper.readValue(json, OperationEvent.class);
            if (operation != null && operation.complete()) {
                LocalDate day = operation.date().atZone(BANK_ZONE).toLocalDate();
                return List.of(
                        KeyValue.pair(Period.DAY + "|" + day + "|" + operation.accountId(), operation),
                        KeyValue.pair(Period.MONTH + "|" + YearMonth.from(day) + "|" + operation.accountId(),
                                operation));
            }
        } catch (JsonProcessingException | IllegalArgumentException e) {
            LOG.warn("Message illisible dans {}", TOPIC, e);
            return List.of();
        }
        LOG.warn("Message incomplet dans {}", TOPIC);
        return List.of();
    }
}
