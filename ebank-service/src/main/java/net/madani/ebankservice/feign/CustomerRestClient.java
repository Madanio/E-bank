package net.madani.ebankservice.feign;

import net.madani.ebankservice.model.Customer;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

// Feign resout l'adresse de CUSTOMER-SERVICE via le discovery et genere l'implementation
@FeignClient(name = "CUSTOMER-SERVICE", configuration = TokenRelayConfig.class)
public interface CustomerRestClient {
    @GetMapping("/customers/{id}")
    Customer getCustomerById(@PathVariable("id") Long id);

    // Client E-Bank rattache au jeton transmis
    @GetMapping("/customers/me")
    Customer getCurrentCustomer();
}
