package net.madani.creditservice;

import com.fasterxml.jackson.databind.ObjectMapper;
import net.madani.creditservice.repository.CreditRepository;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:credit-tests;DB_CLOSE_DELAY=-1",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class CreditSecurityTests {
    private static final FakeKeycloak KEYCLOAK = new FakeKeycloak();
    @DynamicPropertySource
    static void jwtProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", KEYCLOAK::issuer);
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired CreditRepository repository;

    @BeforeEach void clear() { repository.deleteAll(); }
    @AfterAll static void shutdown() { KEYCLOAK.stop(); }

    private String client1() { return KEYCLOAK.token("client-1", "CLIENT"); }
    private String client2() { return KEYCLOAK.token("client-2", "CLIENT"); }
    private String adviser() { return KEYCLOAK.token("counselor-1", "CONSEILLER"); }
    private String chatbot() { return KEYCLOAK.token("technical-bot", "CREDIT_MCP"); }

    private MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder req, String token) {
        return req.header("Authorization", "Bearer " + token);
    }

    private String submit(String token) throws Exception {
        MvcResult response = mvc.perform(auth(post("/credits"), token)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"amount":25000.50,"durationMonths":24}
                """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.reference").isNotEmpty())
            .andExpect(jsonPath("$.status").value("EN_ATTENTE"))
            .andExpect(jsonPath("$.channel").value("ANGULAR"))
            .andExpect(jsonPath("$.submittedAt").isNotEmpty())
            .andReturn();
        return mapper.readTree(response.getResponse().getContentAsString()).path("reference").asText();
    }

    @Test
    void invalidOrMissingTokenIsRejected() throws Exception {
        mvc.perform(get("/credits/me")).andExpect(status().isUnauthorized());
        mvc.perform(auth(get("/credits/me"), KEYCLOAK.expiredToken("client-1", "CLIENT")))
            .andExpect(status().isUnauthorized());
        mvc.perform(auth(get("/credits/me"), KEYCLOAK.tokenForAudience("other", "client-1", "CLIENT")))
            .andExpect(status().isUnauthorized());
        mvc.perform(auth(get("/credits/me"), KEYCLOAK.tokenSignedWithAnotherKey("client-1", "CLIENT")))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void ownerComesFromTokenAndCannotBeOverriddenByBody() throws Exception {
        mvc.perform(auth(post("/credits"), client1()).contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"amount":1000,"durationMonths":12,"customerId":"client-2","channel":"TELEGRAM","status":"ACCEPTEE"}
                """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.customerId").value("client-1"))
            .andExpect(jsonPath("$.channel").value("ANGULAR"))
            .andExpect(jsonPath("$.status").value("EN_ATTENTE"));
        mvc.perform(auth(get("/credits/me"), client2())).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void customerCannotReadOtherCustomerOrAllRequests() throws Exception {
        String reference = submit(client1());
        mvc.perform(auth(get("/credits/" + reference), client1()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.customerId").value("client-1"));
        mvc.perform(auth(get("/credits/" + reference), client2())).andExpect(status().isNotFound());
        mvc.perform(auth(get("/credits/me/" + reference), client2())).andExpect(status().isNotFound());
        mvc.perform(auth(get("/credits/me"), client1())).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(auth(get("/credits/me"), client2())).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(auth(get("/credits"), client1())).andExpect(status().isForbidden());
        mvc.perform(auth(get("/credits"), adviser())).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void decisionRequiresCounselorAndReasonAndCannotBeChanged() throws Exception {
        String reference = submit(client1());
        String url = "/credits/" + reference + "/decision";
        String accept = """
            {"status":"ACCEPTEE","reason":"Dossier complet"}
            """;
        mvc.perform(auth(patch(url), client1()).contentType(MediaType.APPLICATION_JSON).content(accept))
            .andExpect(status().isForbidden());
        mvc.perform(auth(patch(url), adviser()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"status\":\"REFUSEE\",\"reason\":\"  \"}")).andExpect(status().isBadRequest());
        mvc.perform(auth(patch(url), adviser()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"status\":\"EN_ATTENTE\",\"reason\":\"Invalid\"}")).andExpect(status().isBadRequest());
        mvc.perform(auth(patch(url), adviser()).contentType(MediaType.APPLICATION_JSON).content(accept))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACCEPTEE"))
            .andExpect(jsonPath("$.reason").value("Dossier complet")).andExpect(jsonPath("$.decidedAt").isNotEmpty());
        mvc.perform(auth(patch(url), adviser()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"status\":\"REFUSEE\",\"reason\":\"Autre\"}")).andExpect(status().isConflict());
        mvc.perform(auth(get("/credits/" + reference), client1()))
            .andExpect(jsonPath("$.status").value("ACCEPTEE")).andExpect(jsonPath("$.reason").value("Dossier complet"));
    }

    @Test
    void concurrentDecisionsProduceExactlyOneFinalDecision() throws Exception {
        String reference = submit(client1());
        String url = "/credits/" + reference + "/decision";
        String token = adviser();
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> {
                ready.countDown(); start.await();
                return mvc.perform(auth(patch(url), token).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"status\":\"ACCEPTEE\",\"reason\":\"Valide\"}")).andReturn().getResponse().getStatus();
            });
            var second = executor.submit(() -> {
                ready.countDown(); start.await();
                return mvc.perform(auth(patch(url), token).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"status\":\"REFUSEE\",\"reason\":\"Incomplet\"}")).andReturn().getResponse().getStatus();
            });
            boolean bothReady = ready.await(5, TimeUnit.SECONDS);
            start.countDown();
            assertThat(bothReady).isTrue();
            assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                .containsExactlyInAnyOrder(200, 409);
        } finally {
            start.countDown();
        }
        assertThat(repository.findById(reference).orElseThrow().getDecidedAt()).isNotNull();
    }

    @Test
    void badSubmissionsAndCounselorSubmissionAreRejected() throws Exception {
        for (String body : new String[] {
            "{\"amount\":0,\"durationMonths\":12}",
            "{\"amount\":1000.001,\"durationMonths\":12}",
            "{\"amount\":1000,\"durationMonths\":0}",
            "{\"amount\":1000,\"durationMonths\":12.5}",
            "{\"amount\":1000,\"durationMonths\":361}", "{}"
        }) {
            mvc.perform(auth(post("/credits"), client1()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        }
        mvc.perform(auth(post("/credits"), adviser()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"amount\":1000,\"durationMonths\":12}")).andExpect(status().isForbidden());
        assertThat(repository.count()).isZero();
    }

    @Test
    void counselorCanFilterBothChannelsBySubmissionDate() throws Exception {
        submit(client1());
        mvc.perform(auth(get("/credits").param("from", "2000-01-01T00:00:00Z"), adviser()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(auth(get("/credits").param("to", "2000-01-01T00:00:00Z"), adviser()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    private MockHttpServletRequestBuilder mcp(String token, String subject, String body) {
        MockHttpServletRequestBuilder req = auth(post("/mcp"), token)
            .contentType(MediaType.APPLICATION_JSON)
            .header("MCP-Protocol-Version", "2025-06-18")
            .accept(MediaType.APPLICATION_JSON)
            .content(body);
        if (subject != null) req.header("X-Customer-Subject", subject);
        return req;
    }

    private static final String DEPOSIT = """
        {"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"deposer_demande_credit","arguments":{"amount":4000,"durationMonths":12}}}
        """;
    private static final String STATUSES = """
        {"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"consulter_statuts_credit","arguments":{}}}
        """;

    @Test
    void mcpRequiresServiceRoleLinkedSubjectAndConfirmation() throws Exception {
        mvc.perform(mcp(client1(), "client-1", DEPOSIT).header("X-Credit-Confirmed", "true"))
            .andExpect(status().isForbidden());
        mvc.perform(mcp(adviser(), "client-1", STATUSES)).andExpect(status().isForbidden());
        mvc.perform(mcp(KEYCLOAK.tokenWithAuthorizedParty("wrong-service", "other-client", "CREDIT_MCP"),
            "client-1", DEPOSIT).header("X-Credit-Confirmed", "true")).andExpect(status().isForbidden());
        mvc.perform(mcp(chatbot(), null, DEPOSIT).header("X-Credit-Confirmed", "true"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result.isError").value(true));
        mvc.perform(mcp(chatbot(), "client-1", DEPOSIT))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result.isError").value(true));
        mvc.perform(mcp(chatbot(), "client-1", DEPOSIT).header("Origin", "https://unknown.example")
            .header("X-Credit-Confirmed", "true")).andExpect(status().isForbidden());
        assertThat(repository.count()).isZero();
    }

    @Test
    void mcpHandshakeToolListAndTelegramRequestsShareTheAngularDatabase() throws Exception {
        String token = chatbot();
        mvc.perform(mcp(token, null, """
            {"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18"}}
            """)).andExpect(status().isOk()).andExpect(jsonPath("$.result.protocolVersion").value("2025-06-18"));
        mvc.perform(mcp(token, null, """
            {"jsonrpc":"2.0","id":2,"method":"tools/list"}
            """)).andExpect(status().isOk()).andExpect(jsonPath("$.result.tools.length()").value(2));
        submit(client1());
        mvc.perform(mcp(token, "client-1", DEPOSIT).header("X-Credit-Confirmed", "true"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result.isError").value(false))
            .andExpect(jsonPath("$.result.structuredContent.request.channel").value("TELEGRAM"))
            .andExpect(jsonPath("$.result.structuredContent.request.reference").isNotEmpty());
        mvc.perform(auth(get("/credits/me"), client1())).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(mcp(token, "client-1", STATUSES))
            .andExpect(jsonPath("$.result.structuredContent.requests.length()").value(2));
        mvc.perform(mcp(token, "client-2", STATUSES))
            .andExpect(jsonPath("$.result.structuredContent.requests.length()").value(0));
    }
}
