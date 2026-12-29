package net.madani.creditservice.mcp;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.validation.ConstraintViolationException;
import net.madani.creditservice.model.CreditChannel;
import net.madani.creditservice.service.CreditService;
import net.madani.creditservice.web.CreditSubmission;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * MCP Streamable HTTP stateless (JSON-RPC 2.0, protocol 2025-06-18).
 * Only the confidential chatbot client may use it. Customer identity and
 * confirmation are supplied out-of-band by trusted chatbot code, never by the LLM.
 */
@RestController
@RequestMapping("/mcp")
public class CreditMcpController {
    private static final String VERSION = "2025-06-18";
    private static final Set<String> SUPPORTED = Set.of("2025-03-26", VERSION, "2025-11-25");

    private final CreditService credits;
    private final ObjectMapper mapper;
    private final String clientId;

    public CreditMcpController(CreditService credits, ObjectMapper mapper,
                               @Value("${credit.mcp.client-id}") String clientId) {
        this.credits = credits;
        this.mapper = mapper;
        this.clientId = clientId;
    }

    @GetMapping
    public ResponseEntity<Void> noSse() { return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).build(); }

    @DeleteMapping
    public ResponseEntity<Void> noSessions() { return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).build(); }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> handle(@AuthenticationPrincipal Jwt jwt,
                                    @RequestHeader(value = "Origin", required = false) String origin,
                                    @RequestHeader(value = "MCP-Protocol-Version", required = false) String version,
                                    @RequestHeader(value = "X-Customer-Subject", required = false) String subject,
                                    @RequestHeader(value = "X-Credit-Confirmed", required = false) String confirmed,
                                    @RequestBody JsonNode request) {
        // Server-to-server only; no browser Origin is allowed.
        if (origin != null || jwt == null || !clientId.equals(jwt.getClaimAsString("azp")))
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        if (version != null && !SUPPORTED.contains(version))
            return ResponseEntity.badRequest().body(error(null, -32600, "Unsupported MCP protocol version"));
        JsonNode id = request.get("id");
        if (!request.isObject() || !"2.0".equals(request.path("jsonrpc").asText())
            || !request.path("method").isTextual() || (id != null && !(id.isTextual() || id.isIntegralNumber())))
            return ResponseEntity.badRequest().body(error(null, -32600, "Invalid Request"));

        String method = request.path("method").asText();
        // Notifications must never execute a mutating tool.
        if (id == null) return ResponseEntity.accepted().build();
        JsonNode params = request.path("params");
        try {
            return switch (method) {
                case "initialize" -> ResponseEntity.ok(result(id, Map.of(
                    "protocolVersion", SUPPORTED.contains(params.path("protocolVersion").asText())
                        ? params.path("protocolVersion").asText() : VERSION,
                    "capabilities", Map.of("tools", Map.of("listChanged", false)),
                    "serverInfo", Map.of("name", "ebank-credit", "version", "1.0.0"))));
                case "ping" -> ResponseEntity.ok(result(id, Map.of()));
                case "tools/list" -> ResponseEntity.ok(result(id, Map.of("tools", tools())));
                case "tools/call" -> ResponseEntity.ok(result(id, call(params, subject, confirmed)));
                default -> ResponseEntity.ok(error(id, -32601, "Method not found"));
            };
        } catch (IllegalArgumentException | ConstraintViolationException ex) {
            return ResponseEntity.ok(result(id, toolError("Paramètres invalides.")));
        }
    }

    private List<Map<String, Object>> tools() {
        return List.of(
            Map.of("name", "deposer_demande_credit",
                "description", "Dépose une demande après confirmation explicite du client lié à Telegram.",
                "inputSchema", Map.of("type", "object", "properties", Map.of(
                    "amount", Map.of("type", "number", "minimum", 0.01, "maximum", 9999999999999.99),
                    "durationMonths", Map.of("type", "integer", "minimum", 1, "maximum", 360)),
                    "required", List.of("amount", "durationMonths"), "additionalProperties", false)),
            Map.of("name", "consulter_statuts_credit",
                "description", "Liste les demandes du client lié, tous canaux confondus.",
                "inputSchema", Map.of("type", "object", "properties", Map.of(), "additionalProperties", false)));
    }

    private Map<String, Object> call(JsonNode params, String subject, String confirmed) {
        if (subject == null || subject.isBlank() || subject.length() > 255)
            return toolError("Association Telegram vérifiée requise.");
        String name = params.path("name").asText();
        JsonNode args = params.path("arguments");
        if ("deposer_demande_credit".equals(name)) {
            if (!"true".equals(confirmed))
                return toolError("Confirmation explicite requise avant le dépôt.");
            if (!args.isObject() || args.size() != 2 || !args.path("amount").isNumber()
                || !args.path("durationMonths").isIntegralNumber() || !args.path("durationMonths").canConvertToInt())
                return toolError("Montant et durée invalides.");
            CreditSubmission submission = new CreditSubmission(args.path("amount").decimalValue(),
                args.path("durationMonths").intValue());
            return toolSuccess(Map.of("request", credits.submit(subject, submission, CreditChannel.TELEGRAM)));
        }
        if ("consulter_statuts_credit".equals(name)) {
            if (!args.isMissingNode() && (!args.isObject() || !args.isEmpty()))
                return toolError("Aucun argument attendu.");
            return toolSuccess(Map.of("requests", credits.ownRequests(subject)));
        }
        return toolError("Outil inconnu.");
    }

    private Map<String, Object> toolSuccess(Map<String, Object> payload) {
        try {
            return Map.of("content", List.of(Map.of("type", "text", "text", mapper.writeValueAsString(payload))),
                "structuredContent", payload, "isError", false);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Impossible de sérialiser le résultat MCP", e);
        }
    }

    private Map<String, Object> toolError(String message) {
        return Map.of("content", List.of(Map.of("type", "text", "text", message)), "isError", true);
    }

    private ObjectNode result(JsonNode id, Object value) {
        ObjectNode response = mapper.createObjectNode();
        response.put("jsonrpc", "2.0");
        response.set("id", id);
        response.set("result", mapper.valueToTree(value));
        return response;
    }

    private ObjectNode error(JsonNode id, int code, String message) {
        ObjectNode response = mapper.createObjectNode();
        response.put("jsonrpc", "2.0");
        response.set("id", id == null ? mapper.nullNode() : id);
        response.set("error", mapper.valueToTree(Map.of("code", code, "message", message)));
        return response;
    }
}
