package net.madani.analyticsservice;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.apache.kafka.common.serialization.StringSerializer;
import org.apache.kafka.streams.StreamsBuilder;
import org.apache.kafka.streams.TestInputTopic;
import org.apache.kafka.streams.TopologyTestDriver;
import org.apache.kafka.streams.state.KeyValueStore;
import org.junit.jupiter.api.Test;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

// Sans broker : le pilote de test execute la topologie en memoire
class AnalyticsTopologyTests {

    @Test
    void totalsMatchTheOperationsPerDayAndMonth() {
        StreamsBuilder builder = new StreamsBuilder();
        AnalyticsTopology.build(builder, new ObjectMapper().registerModule(new JavaTimeModule()));
        Properties config = new Properties();
        config.put("application.id", "test");
        config.put("bootstrap.servers", "unused:9092");

        try (TopologyTestDriver driver = new TopologyTestDriver(builder.build(), config)) {
            TestInputTopic<String, String> input = driver.createInputTopic(
                    AnalyticsTopology.TOPIC, new StringSerializer(), new StringSerializer());
            input.pipeInput("a", event("a", "DEBIT", "10.10", "2027-01-01T10:00:00Z"));
            input.pipeInput("a", event("a", "DEBIT", "0.20", "2027-01-01T11:00:00Z"));
            input.pipeInput("a", event("a", "CREDIT", "50.00", "2027-01-02T09:00:00Z"));
            input.pipeInput("b", event("b", "CREDIT", "7.00", "2027-01-01T09:00:00Z"));
            input.pipeInput("a", "pas du JSON");
            input.pipeInput("a", "{\"accountId\":\"a\"}");

            KeyValueStore<String, Totals> store = driver.getKeyValueStore(AnalyticsTopology.STORE);
            Totals day = store.get("DAY|2027-01-01|a");
            assertThat(day.count()).isEqualTo(2);
            assertThat(day.totalDebit()).isEqualByComparingTo("10.30");
            assertThat(day.totalCredit()).isEqualByComparingTo("0");
            Totals month = store.get("MONTH|2027-01|a");
            assertThat(month.count()).isEqualTo(3);
            assertThat(month.totalDebit()).isEqualByComparingTo("10.30");
            assertThat(month.totalCredit()).isEqualByComparingTo("50");
            assertThat(store.get("MONTH|2027-01|b").count()).isEqualTo(1);
        }
    }

    private static String event(String account, String type, String amount, String date) {
        return "{\"operationId\":\"x\",\"accountId\":\"%s\",\"type\":\"%s\",\"amount\":%s,\"date\":\"%s\"}"
                .formatted(account, type, amount, date);
    }
}
