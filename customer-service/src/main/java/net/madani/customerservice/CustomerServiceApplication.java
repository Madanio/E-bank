package net.madani.customerservice;

import net.madani.customerservice.entities.Customer;
import net.madani.customerservice.service.CustomerService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import java.util.List;
import java.util.Map;

@SpringBootApplication
public class CustomerServiceApplication {

    // Comptes client1 et client2 de keycloak/import/ebank-realm.json. Yassine n'a pas de compte.
    private static final Map<String, String> DEMO_KEYCLOAK_IDS = Map.of(
            "Mohamed", "11111111-1111-4111-8111-111111111111",
            "Imane", "22222222-2222-4222-8222-222222222222");

    public static void main(String[] args) {
        SpringApplication.run(CustomerServiceApplication.class, args);
    }

    @Bean
    CommandLineRunner commandLineRunner(CustomerService customerService) {
        return args -> {
            List.of("Mohamed", "Imane", "Yassine").forEach(name -> {
                customerService.saveCustomer(Customer.builder()
                        .name(name).email(name + "@gmail.com")
                        .keycloakId(DEMO_KEYCLOAK_IDS.get(name)).build());
            });
        };
    }
}
