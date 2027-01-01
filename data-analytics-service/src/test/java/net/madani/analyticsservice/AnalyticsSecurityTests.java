package net.madani.analyticsservice;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

// Kafka n'est pas demarre pendant ce test
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.kafka.streams.auto-startup=false", "spring.kafka.admin.auto-create=false"})
class AnalyticsSecurityTests {
    private static final FakeKeycloak KEYCLOAK = new FakeKeycloak();

    @MockitoBean
    private TotalsReader reader;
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

    @Test
    void onlyTheConseillerReadsTheFigures() throws Exception {
        assertThat(status(null)).isEqualTo(401);
        assertThat(status(KEYCLOAK.token("client1", "CLIENT"))).isEqualTo(403);
        assertThat(status(KEYCLOAK.token("conseiller", "CONSEILLER"))).isEqualTo(200);
    }

    private int status(String token) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(
                URI.create("http://localhost:" + port + "/analytics/operations"));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString()).statusCode();
    }
}
