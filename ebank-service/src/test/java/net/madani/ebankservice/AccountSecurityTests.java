package net.madani.ebankservice;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import net.madani.ebankservice.entities.BankAccount;
import net.madani.ebankservice.repository.BankAccountRepository;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

// Le serveur de test joue aussi customer-service : il ne reconnait un client que si son jeton est bien transmis.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.kafka.admin.auto-create=false")
class AccountSecurityTests {
    private static final FakeKeycloak KEYCLOAK = new FakeKeycloak();
    // JUnit cree une instance par test, avec de nouveaux jetons
    private static volatile HttpHandler customerService;

    static {
        KEYCLOAK.handle("/customers", exchange -> customerService.handle(exchange));
    }

    private static final String CLIENT1 = "11111111-1111-4111-8111-111111111111";
    private static final String CLIENT2 = "22222222-2222-4222-8222-222222222222";

    private final String client1 = KEYCLOAK.token(CLIENT1, "CLIENT");
    private final String client2 = KEYCLOAK.token(CLIENT2, "CLIENT");
    private final String unlinkedClient = KEYCLOAK.token("sans-fiche-client", "CLIENT");
    private final String conseiller = KEYCLOAK.token("conseiller", "CONSEILLER");
    private final HttpClient http = HttpClient.newHttpClient();

    @Autowired
    private ObjectMapper objectMapper;
    @LocalServerPort
    private int port;
    @Autowired
    private BankAccountRepository accountRepository;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("KEYCLOAK_ISSUER_URI", KEYCLOAK::issuer);
        registry.add("spring.cloud.discovery.client.simple.instances.CUSTOMER-SERVICE[0].uri", KEYCLOAK::baseUrl);
    }

    AccountSecurityTests() {
        Map<String, Integer> idsByToken = Map.of("Bearer " + client1, 1, "Bearer " + client2, 2);
        customerService = exchange -> {
            String authorization = exchange.getRequestHeaders().getFirst("Authorization");
            String path = exchange.getRequestURI().getPath();
            if (("Bearer " + conseiller).equals(authorization) && path.matches("/customers/[123]")) {
                respondCustomer(exchange, path.substring("/customers/".length()));
            } else if (path.equals("/customers/me") && idsByToken.containsKey(String.valueOf(authorization))) {
                respondCustomer(exchange, idsByToken.get(authorization).toString());
            } else {
                FakeKeycloak.respond(exchange, authorization == null ? 401 : 404, "{}");
            }
        };
    }

    private static void respondCustomer(HttpExchange exchange, String id) throws IOException {
        FakeKeycloak.respond(exchange, 200, "{\"id\":" + id + ",\"name\":\"Client " + id + "\"}");
    }

    @AfterAll
    static void stopKeycloak() {
        KEYCLOAK.stop();
    }

    @Test
    void invalidTokensAreRefused() throws Exception {
        assertThat(status("/accounts", null)).isEqualTo(401);
        assertThat(status("/accounts", "pas-un-jeton")).isEqualTo(401);
        assertThat(status("/accounts", KEYCLOAK.expiredToken(CLIENT1, "CONSEILLER"))).isEqualTo(401);
        assertThat(status("/accounts", KEYCLOAK.tokenSignedWithAnotherKey(CLIENT1, "CONSEILLER"))).isEqualTo(401);
        assertThat(status("/accounts", KEYCLOAK.tokenForAudience("account", CLIENT1, "CONSEILLER"))).isEqualTo(401);
        assertThat(status("/accounts", KEYCLOAK.tokenFromIssuer(KEYCLOAK.baseUrl() + "/realms/autre", CLIENT1, "CONSEILLER")))
                .isEqualTo(401);
    }

    @Test
    void userWithoutBankRoleIsRefused() throws Exception {
        assertThat(status("/accounts", KEYCLOAK.token(CLIENT1))).isEqualTo(403);
        assertThat(status("/accounts", KEYCLOAK.token(CLIENT1, "AUTRE"))).isEqualTo(403);
    }

    @Test
    void onlyHealthIsPublicAndTechnicalPagesAreClosed() throws Exception {
        assertThat(status("/actuator/health", null)).isEqualTo(200);
        for (String path : new String[]{"/actuator/env", "/h2-console", "/v3/api-docs"}) {
            assertThat(status(path, conseiller)).as(path).isEqualTo(403);
        }
    }

    @Test
    void clientListsOnlyTheirOwnAccounts() throws Exception {
        assertThat(ids(json("/accounts", client1))).containsExactlyInAnyOrderElementsOf(accountIds(1L));
        assertThat(ids(json("/accounts", client2))).containsExactlyInAnyOrderElementsOf(accountIds(2L));
    }

    @Test
    void clientReadsOnlyTheirOwnAccount() throws Exception {
        String accountOfClient1 = accountIds(1L).get(0);
        assertThat(json("/accounts/" + accountOfClient1, client1).at("/customer/id").asInt()).isEqualTo(1);
        assertThat(status("/accounts/" + accountOfClient1, client2)).isEqualTo(403);
    }

    @Test
    void clientWithoutCustomerRecordIsRefused() throws Exception {
        assertThat(status("/accounts", unlinkedClient)).isEqualTo(403);
        assertThat(status("/accounts/" + accountIds(1L).get(0), unlinkedClient)).isEqualTo(403);
    }

    @Test
    void conseillerReadsAllAccounts() throws Exception {
        assertThat(ids(json("/accounts", conseiller))).containsAll(accountIds(1L)).containsAll(accountIds(2L));
        assertThat(json("/accounts/" + accountIds(2L).get(0), conseiller).at("/customer/id").asInt()).isEqualTo(2);
    }

    @Test
    void onlyConseillerCreatesAccounts() throws Exception {
        String body = "{\"customerId\":3,\"type\":\"CURRENT_ACCOUNT\",\"balance\":10}";
        long before = accountRepository.count();
        assertThat(send("/accounts", null, body).statusCode()).isEqualTo(401);
        assertThat(send("/accounts", client1, body).statusCode()).isEqualTo(403);
        assertThat(accountRepository.count()).isEqualTo(before);
        assertThat(send("/accounts", conseiller, body).statusCode()).isEqualTo(200);
        assertThat(accountRepository.count()).isEqualTo(before + 1);
    }

    @Test
    void invalidAccountIsRefused() throws Exception {
        long before = accountRepository.count();
        for (String body : List.of(
                "{\"balance\":10}",
                "{\"customerId\":999,\"balance\":10}",
                "{\"customerId\":3,\"balance\":-1}")) {
            assertThat(send("/accounts", conseiller, body).statusCode()).as(body).isEqualTo(400);
        }
        assertThat(accountRepository.count()).isEqualTo(before);
    }

    @Test
    void unknownAccountStays404() throws Exception {
        assertThat(status("/accounts/inconnu", client1)).isEqualTo(404);
    }

    private List<String> accountIds(Long customerId) {
        return accountRepository.findByCustomerId(customerId).stream().map(BankAccount::getId).toList();
    }

    private static List<String> ids(JsonNode accounts) {
        List<String> ids = new ArrayList<>();
        accounts.forEach(account -> ids.add(account.get("id").asText()));
        return ids;
    }

    private int status(String path, String token) throws Exception {
        return send(path, token, null).statusCode();
    }

    private JsonNode json(String path, String token) throws Exception {
        HttpResponse<String> response = send(path, token, null);
        assertThat(response.statusCode()).isEqualTo(200);
        return objectMapper.readTree(response.body());
    }

    // GET si body est null, POST sinon
    private HttpResponse<String> send(String path, String token, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body));
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
