package net.madani.analyticsservice;

import org.apache.kafka.streams.KafkaStreams;
import org.apache.kafka.streams.KeyValue;
import org.apache.kafka.streams.StoreQueryParameters;
import org.apache.kafka.streams.errors.InvalidStateStoreException;
import org.apache.kafka.streams.state.KeyValueIterator;
import org.apache.kafka.streams.state.QueryableStoreTypes;
import org.apache.kafka.streams.state.ReadOnlyKeyValueStore;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.config.StreamsBuilderFactoryBean;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

// Lit les cumuls dans le magasin de Kafka Streams (une seule instance du service)
@Component
public class TotalsReader {
    private final StreamsBuilderFactoryBean streams;

    public TotalsReader(StreamsBuilderFactoryBean streams) {
        this.streams = streams;
    }

    // Periodes les plus recentes d'abord
    public List<Totals> read(Period period) {
        KafkaStreams kafkaStreams = streams.getKafkaStreams();
        if (kafkaStreams == null) {
            throw notReady();
        }
        try {
            ReadOnlyKeyValueStore<String, Totals> store = kafkaStreams.store(StoreQueryParameters.fromNameAndType(
                    AnalyticsTopology.STORE, QueryableStoreTypes.keyValueStore()));
            List<Totals> totals = new ArrayList<>();
            try (KeyValueIterator<String, Totals> entries = store.all()) {
                while (entries.hasNext()) {
                    KeyValue<String, Totals> entry = entries.next();
                    if (entry.key.startsWith(period + "|")) {
                        totals.add(entry.value);
                    }
                }
            }
            totals.sort(Comparator.comparing(Totals::period).reversed().thenComparing(Totals::accountId));
            return totals;
        } catch (InvalidStateStoreException | IllegalStateException e) {
            throw notReady();
        }
    }

    private static ResponseStatusException notReady() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Analytics not ready");
    }
}
