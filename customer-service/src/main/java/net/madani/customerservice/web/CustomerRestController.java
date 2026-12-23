package net.madani.customerservice.web;

import net.madani.customerservice.entities.Customer;
import net.madani.customerservice.service.CustomerService;
import org.springframework.security.access.prepost.PostAuthorize;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class CustomerRestController {
    private final CustomerService customerService;

    public CustomerRestController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @GetMapping("/customers")
    @PreAuthorize("hasRole('CONSEILLER')")
    public List<Customer> getAllCustomers() {
        return customerService.getAllCustomers();
    }

    // L'identite vient du jeton, jamais d'un parametre
    @GetMapping("/customers/me")
    @PreAuthorize("hasRole('CLIENT')")
    public Customer getCurrentCustomer(Authentication authentication) {
        return customerService.findCustomerByKeycloakId(authentication.getName());
    }

    // Un client ne lit que sa propre fiche
    @GetMapping("/customers/{id}")
    @PreAuthorize("hasAnyRole('CLIENT', 'CONSEILLER')")
    @PostAuthorize("hasRole('CONSEILLER') or returnObject.keycloakId == authentication.name")
    public Customer findCustomerById(@PathVariable Long id) {
        return customerService.findCustomerById(id);
    }

    @PostMapping("/customers")
    @PreAuthorize("hasRole('CONSEILLER')")
    public Customer saveCustomer(@RequestBody Customer customer) {
        return customerService.saveCustomer(customer);
    }
}
