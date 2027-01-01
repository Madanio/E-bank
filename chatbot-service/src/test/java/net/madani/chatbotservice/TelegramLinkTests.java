package net.madani.chatbotservice;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.madani.chatbotservice.repository.LinkCodeRepository;
import net.madani.chatbotservice.repository.TelegramLinkRepository;
import net.madani.chatbotservice.service.LinkResult;
import net.madani.chatbotservice.service.TelegramLinkService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TelegramLinkTests {
    private static final FakeKeycloak KEYCLOAK = new FakeKeycloak();
    private static final String CLIENT1 = "11111111-1111-4111-8111-111111111111";
    private static final String CLIENT2 = "22222222-2222-4222-8222-222222222222";
    private static final String[][] ROUTES = {
            {"GET", "/telegram/link"}, {"POST", "/telegram/link/code"}, {"DELETE", "/telegram/link"}};

    private final String client1 = KEYCLOAK.token(CLIENT1, "CLIENT");
    private final String client2 = KEYCLOAK.token(CLIENT2, "CLIENT");
    private final HttpClient http = HttpClient.newHttpClient();
    // A la milliseconde : H2 arrondit a la microseconde, l'horloge Windows est plus precise
    private final Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);

    @MockitoBean
    private Clock clock;
    @Autowired
    private TelegramLinkService linkService;
    @Autowired
    private LinkCodeRepository codeRepository;
    @Autowired
    private TelegramLinkRepository linkRepository;
    @Autowired
    private ObjectMapper objectMapper;
    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("KEYCLOAK_ISSUER_URI", KEYCLOAK::issuer);
    }

    @AfterAll
    static void stopKeycloak() {
        KEYCLOAK.stop();
    }

    @BeforeEach
    void reset() {
        when(clock.instant()).thenReturn(now);
        codeRepository.deleteAll();
        linkRepository.deleteAll();
    }

    @Test
    void invalidTokensAreRefused() throws Exception {
        for (String[] route : ROUTES) {
            for (String token : new String[]{null, "pas-un-jeton",
                    KEYCLOAK.expiredToken(CLIENT1, "CLIENT"),
                    KEYCLOAK.tokenSignedWithAnotherKey(CLIENT1, "CLIENT"),
                    KEYCLOAK.tokenForAudience("account", CLIENT1, "CLIENT"),
                    KEYCLOAK.tokenFromIssuer(KEYCLOAK.baseUrl() + "/realms/autre", CLIENT1, "CLIENT")}) {
                assertThat(send(route[0], route[1], token).statusCode()).as(route[0]).isEqualTo(401);
            }
        }
    }

    @Test
    void onlyClientsManageALink() throws Exception {
        for (String[] route : ROUTES) {
            assertThat(send(route[0], route[1], KEYCLOAK.token("conseiller", "CONSEILLER")).statusCode())
                    .as(route[0]).isEqualTo(403);
            assertThat(send(route[0], route[1], KEYCLOAK.token(CLIENT1)).statusCode()).as(route[0]).isEqualTo(403);
        }
        assertThat(codeRepository.count()).isZero();
    }

    @Test
    void clientLinksThenUnlinksTelegram() throws Exception {
        assertThat(status(client1).get("linked").asBoolean()).isFalse();

        assertThat(linkService.link(newCode(client1), 42, "Mohamed")).isEqualTo(LinkResult.LINKED);
        assertThat(status(client1).get("linked").asBoolean()).isTrue();
        assertThat(status(client1).get("telegramName").asText()).isEqualTo("Mohamed");
        assertThat(linkService.findKeycloakId(42)).contains(CLIENT1);
        assertThat(status(client2).get("linked").asBoolean()).isFalse();

        assertThat(send("DELETE", "/telegram/link", client2).statusCode()).isEqualTo(204);
        assertThat(linkService.findKeycloakId(42)).contains(CLIENT1);
        assertThat(send("DELETE", "/telegram/link", client1).statusCode()).isEqualTo(204);
        assertThat(linkService.findKeycloakId(42)).isEmpty();
    }

    @Test
    void codeWorksOnlyOnce() throws Exception {
        String code = newCode(client1);
        assertThat(linkService.link(code, 42, "A")).isEqualTo(LinkResult.LINKED);
        assertThat(linkService.link(code, 43, "B")).isEqualTo(LinkResult.INVALID_CODE);
        assertThat(linkService.findKeycloakId(43)).isEmpty();
    }

    @Test
    void simultaneousUsesOfACodeCreateOneLink() throws Exception {
        String code = newCode(client1);
        List<Callable<LinkResult>> attempts = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            long telegramUserId = 100 + i;
            attempts.add(() -> linkService.link(code, telegramUserId, "T"));
        }
        List<LinkResult> results = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
            for (Future<LinkResult> result : executor.invokeAll(attempts)) {
                results.add(result.get());
            }
        }
        assertThat(results).containsOnlyOnce(LinkResult.LINKED);
        assertThat(linkRepository.count()).isEqualTo(1);
    }

    @Test
    void codeExpiresAfterTenMinutes() throws Exception {
        String code = newCode(client1);
        when(clock.instant()).thenReturn(now.plus(Duration.ofMinutes(10)));
        assertThat(linkService.link(code, 42, "A")).isEqualTo(LinkResult.INVALID_CODE);
        when(clock.instant()).thenReturn(now.plus(Duration.ofMinutes(10)).minusSeconds(1));
        assertThat(linkService.link(code, 42, "A")).isEqualTo(LinkResult.LINKED);
    }

    @Test
    void newCodeCancelsThePreviousOne() throws Exception {
        String first = newCode(client1);
        String second = newCode(client1);
        assertThat(linkService.link(first, 42, "A")).isEqualTo(LinkResult.INVALID_CODE);
        assertThat(linkService.link(second, 42, "A")).isEqualTo(LinkResult.LINKED);
    }

    @Test
    void unlinkCancelsThePendingCode() throws Exception {
        String code = newCode(client1);
        send("DELETE", "/telegram/link", client1);
        assertThat(linkService.link(code, 42, "A")).isEqualTo(LinkResult.INVALID_CODE);
    }

    @Test
    void telegramAccountBelongsToOneClient() throws Exception {
        linkService.link(newCode(client1), 42, "A");
        assertThat(linkService.link(newCode(client2), 42, "A")).isEqualTo(LinkResult.TELEGRAM_ALREADY_LINKED);
        assertThat(linkService.findKeycloakId(42)).contains(CLIENT1);
    }

    @Test
    void clientCanSwitchToAnotherTelegramAccount() throws Exception {
        linkService.link(newCode(client1), 42, "Ancien");
        assertThat(linkService.link(newCode(client1), 43, "Nouveau")).isEqualTo(LinkResult.LINKED);
        assertThat(linkService.findKeycloakId(42)).isEmpty();
        assertThat(linkService.findKeycloakId(43)).contains(CLIENT1);
    }

    @Test
    void codeIsEasyToTypeAndNeverStoredInClear() throws Exception {
        String code = newCode(client1);
        assertThat(code).matches("[A-HJKMNP-Z2-9]{10}");
        assertThat(codeRepository.findById(CLIENT1).orElseThrow().getCodeHash()).doesNotContain(code).hasSize(64);
        String typed = " " + code.substring(0, 5).toLowerCase() + "-" + code.substring(5) + " ";
        assertThat(linkService.link(typed, 42, "A")).isEqualTo(LinkResult.LINKED);
    }

    @Test
    void unknownCodeIsRefused() {
        assertThat(linkService.link("ABCDEFGHJK", 42, "A")).isEqualTo(LinkResult.INVALID_CODE);
        assertThat(linkService.link("", 42, "A")).isEqualTo(LinkResult.INVALID_CODE);
    }

    private String newCode(String token) throws Exception {
        JsonNode body = json(send("POST", "/telegram/link/code", token));
        assertThat(Instant.parse(body.get("expiresAt").asText())).isEqualTo(now.plus(Duration.ofMinutes(10)));
        return body.get("code").asText();
    }

    private JsonNode status(String token) throws Exception {
        return json(send("GET", "/telegram/link", token));
    }

    private JsonNode json(HttpResponse<String> response) throws Exception {
        assertThat(response.statusCode()).isEqualTo(200);
        return objectMapper.readTree(response.body());
    }

    private HttpResponse<String> send(String method, String path, String token) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(method, HttpRequest.BodyPublishers.noBody());
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
