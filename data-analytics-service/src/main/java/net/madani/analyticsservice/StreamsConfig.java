package net.madani.analyticsservice;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.streams.StreamsBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafkaStreams;

@Configuration
@EnableKafkaStreams
public class StreamsConfig {

    @Autowired
    void topology(StreamsBuilder builder, ObjectMapper objectMapper) {
        AnalyticsTopology.build(builder, objectMapper);
    }
}
