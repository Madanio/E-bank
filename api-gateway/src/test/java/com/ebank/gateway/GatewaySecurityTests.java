package com.ebank.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Un serveur local joue Keycloak (clés publiques) et un microservice qui renvoie le jeton reçu. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewaySecurityTests {

	private static final RSAKey KEY = newKey();
	private static final RSAKey UNKNOWN_KEY = newKey();
	private static final HttpServer SERVER = startServer();
	private static final String BASE = "http://localhost:" + SERVER.getAddress().getPort();
	private static final String ISSUER = BASE + "/realms/ebank";

	private final HttpClient http = HttpClient.newHttpClient();

	@Value("${local.server.port}")
	private int port;

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry registry) {
		registry.add("KEYCLOAK_ISSUER_URI", () -> ISSUER);
		registry.add("spring.cloud.gateway.server.webflux.routes[0].id", () -> "echo");
		registry.add("spring.cloud.gateway.server.webflux.routes[0].uri", () -> BASE);
		registry.add("spring.cloud.gateway.server.webflux.routes[0].predicates[0]", () -> "Path=/echo");
	}

	@AfterAll
	static void stopServer() {
		SERVER.stop(0);
	}

	@Test
	void validTokenIsForwardedToTheService() throws Exception {
		String token = token(KEY, ISSUER, "ebank-api", 300);
		HttpResponse<String> response = get("/echo", token);
		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).isEqualTo("Bearer " + token);
	}

	@Test
	void missingTokenIsRefused() throws Exception {
		assertThat(get("/echo", null).statusCode()).isEqualTo(401);
	}

	@Test
	void malformedTokenIsRefused() throws Exception {
		assertThat(get("/echo", "pas-un-jeton").statusCode()).isEqualTo(401);
	}

	@Test
	void expiredTokenIsRefused() throws Exception {
		assertThat(get("/echo", token(KEY, ISSUER, "ebank-api", -300)).statusCode()).isEqualTo(401);
	}

	@Test
	void tokenSignedWithAnotherKeyIsRefused() throws Exception {
		assertThat(get("/echo", token(UNKNOWN_KEY, ISSUER, "ebank-api", 300)).statusCode()).isEqualTo(401);
	}

	@Test
	void tokenFromAnotherIssuerIsRefused() throws Exception {
		assertThat(get("/echo", token(KEY, BASE + "/realms/autre", "ebank-api", 300)).statusCode()).isEqualTo(401);
	}

	@Test
	void tokenForAnotherAudienceIsRefused() throws Exception {
		assertThat(get("/echo", token(KEY, ISSUER, "account", 300)).statusCode()).isEqualTo(401);
	}

	@Test
	void healthIsPublic() throws Exception {
		assertThat(get("/actuator/health", null).statusCode()).isEqualTo(200);
	}

	@Test
	void preflightIsAcceptedOnlyFromAngular() throws Exception {
		HttpResponse<String> angular = preflight("http://localhost:4200");
		assertThat(angular.statusCode()).isEqualTo(200);
		assertThat(angular.headers().firstValue("Access-Control-Allow-Origin")).contains("http://localhost:4200");
		assertThat(preflight("http://evil.example").statusCode()).isEqualTo(403);
	}

	private HttpResponse<String> get(String path, String token) throws Exception {
		HttpRequest.Builder request = HttpRequest.newBuilder(uri(path));
		if (token != null) {
			request.header("Authorization", "Bearer " + token);
		}
		return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
	}

	private HttpResponse<String> preflight(String origin) throws Exception {
		return http.send(HttpRequest.newBuilder(uri("/echo"))
				.method("OPTIONS", HttpRequest.BodyPublishers.noBody())
				.header("Origin", origin)
				.header("Access-Control-Request-Method", "POST")
				.header("Access-Control-Request-Headers", "authorization,content-type")
				.build(), HttpResponse.BodyHandlers.ofString());
	}

	private URI uri(String path) {
		return URI.create("http://localhost:" + port + path);
	}

	private static String token(RSAKey key, String issuer, String audience, long expiresInSeconds) throws Exception {
		Instant expiry = Instant.now().plusSeconds(expiresInSeconds);
		SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(KEY.getKeyID()).build(),
				new JWTClaimsSet.Builder().subject("client1").issuer(issuer).audience(audience)
						.issueTime(Date.from(expiry.minusSeconds(600))).expirationTime(Date.from(expiry)).build());
		jwt.sign(new RSASSASigner(key));
		return jwt.serialize();
	}

	private static RSAKey newKey() {
		try {
			return new RSAKeyGenerator(2048).keyID("test").generate();
		}
		catch (Exception ex) {
			throw new IllegalStateException(ex);
		}
	}

	private static HttpServer startServer() {
		try {
			HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
			String base = "http://localhost:" + server.getAddress().getPort();
			server.createContext("/realms/ebank/.well-known/openid-configuration", exchange -> respond(exchange,
					"{\"issuer\":\"%s/realms/ebank\",\"jwks_uri\":\"%s/jwks\",\"subject_types_supported\":[\"public\"]}"
							.formatted(base, base)));
			server.createContext("/jwks", exchange -> respond(exchange, new JWKSet(KEY.toPublicJWK()).toString()));
			server.createContext("/echo",
					exchange -> respond(exchange, exchange.getRequestHeaders().getFirst("Authorization")));
			server.start();
			return server;
		}
		catch (Exception ex) {
			throw new IllegalStateException(ex);
		}
	}

	private static void respond(HttpExchange exchange, String body) throws java.io.IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().set("Content-Type", "application/json");
		exchange.sendResponseHeaders(200, bytes.length);
		exchange.getResponseBody().write(bytes);
		exchange.close();
	}

}
