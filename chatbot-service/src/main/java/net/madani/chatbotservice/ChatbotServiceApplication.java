package net.madani.chatbotservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import java.time.Clock;

@SpringBootApplication
public class ChatbotServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(ChatbotServiceApplication.class, args);
    }

    // Remplacee dans les tests pour verifier l'expiration des codes
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
