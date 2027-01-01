package net.madani.creditservice;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;

// Remplace Keycloak pendant les tests : publie une cle et signe de vrais jetons.
class FakeKeycloak {
    static final String AUDIENCE = "ebank-api";

    private final RSAKey key = newKey();
    private final HttpServer server;

    FakeKeycloak() {
        try {
            server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        handle("/realms/ebank/.well-known/openid-configuration", exchange -> respond(exchange, 200,
                "{\"issuer\":\"%s\",\"jwks_uri\":\"%s/jwks\",\"subject_types_supported\":[\"public\"]}"
                        .formatted(issuer(), baseUrl())));
        handle("/jwks", exchange -> respond(exchange, 200, new JWKSet(key.toPublicJWK()).toString()));
        server.start();
    }

    void handle(String path, HttpHandler handler) {
        server.createContext(path, handler);
    }

    void stop() {
        server.stop(0);
    }

    String baseUrl() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    String issuer() {
        return baseUrl() + "/realms/ebank";
    }

    String token(String subject, String... roles) {
        return token(key, issuer(), AUDIENCE, 300, subject, roles);
    }

    String expiredToken(String subject, String... roles) {
        return token(key, issuer(), AUDIENCE, -300, subject, roles);
    }

    String tokenFromIssuer(String issuer, String subject, String... roles) {
        return token(key, issuer, AUDIENCE, 300, subject, roles);
    }

    String tokenForAudience(String audience, String subject, String... roles) {
        return token(key, issuer(), audience, 300, subject, roles);
    }

    String tokenSignedWithAnotherKey(String subject, String... roles) {
        return token(newKey(), issuer(), AUDIENCE, 300, subject, roles);
    }

    String tokenWithAuthorizedParty(String subject, String azp, String... roles) {
        return tokenForParty(key, issuer(), AUDIENCE, 300, subject, azp, roles);
    }

    private static String token(RSAKey key, String issuer, String audience, long expiresInSeconds,
                                String subject, String... roles) {
        String azp = List.of(roles).contains("CREDIT_MCP") ? "ebank-chatbot" : "ebank-web";
        return tokenForParty(key, issuer, audience, expiresInSeconds, subject, azp, roles);
    }

    private static String tokenForParty(RSAKey key, String issuer, String audience, long expiresInSeconds,
                                        String subject, String azp, String... roles) {
        Instant expiry = Instant.now().plusSeconds(expiresInSeconds);
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("test").build(),
                new JWTClaimsSet.Builder()
                        .subject(subject).issuer(issuer).audience(audience)
                        .issueTime(Date.from(expiry.minusSeconds(600))).expirationTime(Date.from(expiry))
                        .claim("azp", azp)
                        .claim("realm_access", Map.of("roles", List.of(roles)))
                        .build());
        try {
            jwt.sign(new RSASSASigner(key));
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
        return jwt.serialize();
    }

    private static RSAKey newKey() {
        try {
            return new RSAKeyGenerator(2048).keyID("test").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
