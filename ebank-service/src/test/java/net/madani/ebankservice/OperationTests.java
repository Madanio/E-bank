package net.madani.ebankservice;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.madani.ebankservice.entities.BankAccount;
import net.madani.ebankservice.repository.BankAccountRepository;
import net.madani.ebankservice.repository.OperationRepository;
import net.madani.ebankservice.service.OperationService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.YearMonth;
import java.util.Date;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.kafka.admin.auto-create=false")
class OperationTests {
    private static final FakeKeycloak KEYCLOAK = new FakeKeycloak();

    static {
        // Le client du jeton est le client 1
        KEYCLOAK.handle("/customers/me", exchange -> FakeKeycloak.respond(exchange, 200, "{\"id\":1}"));
    }

    private final HttpClient http = HttpClient.newHttpClient();
    private final String conseiller = KEYCLOAK.token("conseiller", "CONSEILLER");
    private final String client = KEYCLOAK.token("client1", "CLIENT");

    @MockitoBean
    private KafkaTemplate<String, String> kafka;
    @Autowired
    private BankAccountRepository accounts;
    @Autowired
    private OperationRepository operations;
    @Autowired
    private ObjectMapper objectMapper;
    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("KEYCLOAK_ISSUER_URI", KEYCLOAK::issuer);
        registry.add("spring.cloud.discovery.client.simple.instances.CUSTOMER-SERVICE[0].uri", KEYCLOAK::baseUrl);
    }

    @AfterAll
    static void stopKeycloak() {
        KEYCLOAK.stop();
    }

    @Test
    void debitChangesBalanceAppearsInMonthAndIsPublished() throws Exception {
        when(kafka.send(anyString(), anyString(), anyString())).thenReturn(new CompletableFuture<>());
        String id = newAccount(1L, "100.00");

        assertThat(post(conseiller, id, "DEBIT", "30.10").statusCode()).isEqualTo(200);

        assertThat(balance(id)).isEqualByComparingTo("69.90");
        JsonNode month = objectMapper.readTree(get(client, id).body());
        assertThat(month).hasSize(1);
        assertThat(month.get(0).get("balanceAfter").decimalValue()).isEqualByComparingTo("69.90");
        ArgumentCaptor<String> event = ArgumentCaptor.forClass(String.class);
        verify(kafka).send(eq("ebank.operations"), eq(id), event.capture());
        JsonNode json = objectMapper.readTree(event.getValue());
        assertThat(json.get("type").asText()).isEqualTo("DEBIT");
        assertThat(json.get("accountId").asText()).isEqualTo(id);
        assertThat(json.get("amount").decimalValue()).isEqualByComparingTo("30.10");
    }

    @Test
    void refusedOperationsChangeNothingAndPublishNothing() throws Exception {
        String id = newAccount(1L, "10.00");
        assertThat(post(conseiller, id, "DEBIT", "10.01").statusCode()).isEqualTo(409);
        assertThat(post(conseiller, id, "CREDIT", "0").statusCode()).isEqualTo(400);
        assertThat(post(conseiller, id, "CREDIT", "-5").statusCode()).isEqualTo(400);
        assertThat(post(conseiller, id, "CREDIT", "1.001").statusCode()).isEqualTo(400);
        assertThat(post(conseiller, "inconnu", "CREDIT", "5").statusCode()).isEqualTo(404);
        assertThat(post(client, id, "CREDIT", "5").statusCode()).isEqualTo(403);
        assertThat(balance(id)).isEqualByComparingTo("10.00");
        verify(kafka, never()).send(anyString(), eq(id), any());
    }

    @Test
    void clientCannotReadAnotherCustomersOperations() throws Exception {
        String other = newAccount(2L, "10.00");
        assertThat(get(client, other).statusCode()).isEqualTo(403);
        assertThat(get(conseiller, other).statusCode()).isEqualTo(200);
        assertThat(get(null, other).statusCode()).isEqualTo(401);
    }

    private String newAccount(Long customerId, String balance) {
        return accounts.save(BankAccount.builder().id(UUID.randomUUID().toString()).createdAt(new Date())
                .type("CURRENT_ACCOUNT").customerId(customerId).balance(new BigDecimal(balance)).build()).getId();
    }

    private BigDecimal balance(String id) {
        return accounts.findById(id).orElseThrow().getBalance();
    }

    private HttpResponse<String> post(String token, String accountId, String type, String amount) throws Exception {
        String body = "{\"accountId\":\"%s\",\"type\":\"%s\",\"amount\":%s}".formatted(accountId, type, amount);
        return send(request("/operations", token).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)));
    }

    private HttpResponse<String> get(String token, String accountId) throws Exception {
        String month = YearMonth.now(OperationService.BANK_ZONE).toString();
        return send(request("/operations?accountId=" + accountId + "&month=" + month, token));
    }

    private HttpRequest.Builder request(String path, String token) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return request;
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
