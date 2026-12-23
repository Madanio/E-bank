package net.madani.customerservice;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.madani.customerservice.repository.CustomerRepository;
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

import static org.assertj.core.api.Assertions.assertThat;

// Les donnees viennent de CustomerServiceApplication : 1 Mohamed (client1), 2 Imane (client2), 3 Yassine (sans compte).
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CustomerSecurityTests {
    private static final FakeKeycloak KEYCLOAK = new FakeKeycloak();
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
    private CustomerRepository customerRepository;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("KEYCLOAK_ISSUER_URI", KEYCLOAK::issuer);
    }

    @AfterAll
    static void stopKeycloak() {
        KEYCLOAK.stop();
    }

    @Test
    void invalidTokensAreRefused() throws Exception {
        assertThat(status("/customers/1", null)).isEqualTo(401);
        assertThat(status("/customers/1", "pas-un-jeton")).isEqualTo(401);
        assertThat(status("/customers/1", KEYCLOAK.expiredToken(CLIENT1, "CONSEILLER"))).isEqualTo(401);
        assertThat(status("/customers/1", KEYCLOAK.tokenSignedWithAnotherKey(CLIENT1, "CONSEILLER"))).isEqualTo(401);
        assertThat(status("/customers/1", KEYCLOAK.tokenForAudience("account", CLIENT1, "CONSEILLER"))).isEqualTo(401);
        assertThat(status("/customers/1", KEYCLOAK.tokenFromIssuer(KEYCLOAK.baseUrl() + "/realms/autre", CLIENT1, "CONSEILLER")))
                .isEqualTo(401);
    }

    @Test
    void userWithoutBankRoleIsRefused() throws Exception {
        assertThat(status("/customers/1", KEYCLOAK.token(CLIENT1))).isEqualTo(403);
        assertThat(status("/customers/1", KEYCLOAK.token(CLIENT1, "AUTRE"))).isEqualTo(403);
    }

    @Test
    void onlyHealthIsPublicAndTechnicalPagesAreClosed() throws Exception {
        assertThat(status("/actuator/health", null)).isEqualTo(200);
        for (String path : new String[]{"/actuator/env", "/h2-console", "/v3/api-docs"}) {
            assertThat(status(path, conseiller)).as(path).isEqualTo(403);
        }
    }

    @Test
    void clientReadsOnlyTheirOwnRecord() throws Exception {
        assertThat(json("/customers/1", client1).get("name").asText()).isEqualTo("Mohamed");
        assertThat(status("/customers/1", client2)).isEqualTo(403);
        // keycloakId null : ne doit correspondre a personne
        assertThat(status("/customers/3", unlinkedClient)).isEqualTo(403);
    }

    @Test
    void currentCustomerComesFromTheToken() throws Exception {
        assertThat(json("/customers/me", client1).get("name").asText()).isEqualTo("Mohamed");
        assertThat(json("/customers/me", client2).get("name").asText()).isEqualTo("Imane");
        assertThat(status("/customers/me", unlinkedClient)).isEqualTo(404);
        assertThat(status("/customers/me", conseiller)).isEqualTo(403);
    }

    @Test
    void onlyConseillerListsCustomers() throws Exception {
        assertThat(status("/customers", client1)).isEqualTo(403);
        assertThat(json("/customers", conseiller).size()).isGreaterThanOrEqualTo(3);
        assertThat(json("/customers/2", conseiller).get("name").asText()).isEqualTo("Imane");
    }

    @Test
    void onlyConseillerCreatesCustomers() throws Exception {
        String body = "{\"name\":\"Test\",\"email\":\"test@ebank.local\"}";
        long before = customerRepository.count();
        assertThat(send("/customers", null, body).statusCode()).isEqualTo(401);
        assertThat(send("/customers", client1, body).statusCode()).isEqualTo(403);
        assertThat(customerRepository.count()).isEqualTo(before);
        assertThat(send("/customers", conseiller, body).statusCode()).isEqualTo(200);
        assertThat(customerRepository.count()).isEqualTo(before + 1);
    }

    @Test
    void creationNeverOverwritesAnExistingCustomer() throws Exception {
        HttpResponse<String> response = send("/customers", conseiller, "{\"id\":1,\"name\":\"Autre\"}");
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(response.body()).get("id").asInt()).isNotEqualTo(1);
        assertThat(json("/customers/me", client1).get("name").asText()).isEqualTo("Mohamed");
    }

    @Test
    void keycloakUserIsLinkedToOneCustomerOnly() throws Exception {
        String body = "{\"name\":\"Doublon\",\"keycloakId\":\"" + CLIENT1 + "\"}";
        assertThat(send("/customers", conseiller, body).statusCode()).isEqualTo(409);
        assertThat(json("/customers/me", client1).get("name").asText()).isEqualTo("Mohamed");
    }

    @Test
    void unknownCustomerStays404() throws Exception {
        assertThat(status("/customers/999", conseiller)).isEqualTo(404);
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
