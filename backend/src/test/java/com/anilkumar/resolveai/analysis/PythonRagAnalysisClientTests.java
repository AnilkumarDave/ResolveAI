package com.anilkumar.resolveai.analysis;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpServer;
import jakarta.validation.Validation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PythonRagAnalysisClientTests {
    private static final String DESCRIPTION = "Synthetic VPN incident";
    private static final String VALID = """
            {"description":"Synthetic VPN incident","analysis":{
            "category":"Network","severity":"Medium","summary":"VPN unavailable",
            "troubleshooting_steps":["Check connectivity"],"escalation_required":false,
            "source_document_ids":[]}}
            """;

    private final AtomicReference<String> response = new AtomicReference<>(VALID);
    private final AtomicInteger status = new AtomicInteger(200);
    private final AtomicInteger requests = new AtomicInteger();
    private final AtomicInteger delayMillis = new AtomicInteger();
    private final AtomicInteger chunked = new AtomicInteger();
    private HttpServer server;
    private PythonRagAnalysisClient client;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/incidents/analyse/rag", exchange -> {
            requests.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            try {
                Thread.sleep(delayMillis.get());
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                exchange.close();
                return;
            }
            byte[] data = response.get().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status.get(), chunked.get() == 1 ? 0 : data.length);
            try (var output = exchange.getResponseBody()) {
                output.write(data);
            } catch (IOException ignored) {
                // The client may close the stream after rejecting an oversized response.
            }
        });
        server.start();
        client = new PythonRagAnalysisClient(
                Validation.buildDefaultValidatorFactory().getValidator(),
                "http://127.0.0.1:" + server.getAddress().getPort(),
                Duration.ofSeconds(2), Duration.ofSeconds(2));
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void acceptsNestedSnakeCaseResponseAndEmptyLists() {
        response.set(VALID.replace("[\"Check connectivity\"]", "[]"));
        IncidentAnalysis result = client.analyse(DESCRIPTION);
        assertEquals("Network", result.category());
        assertEquals(Boolean.FALSE, result.escalationRequired());
        assertTrue(result.troubleshootingSteps().isEmpty());
        assertTrue(result.sourceDocumentIds().isEmpty());
    }

    @Test
    void rejectsMissingFieldsAndNullListElements() {
        List<String> omissions = List.of(
                "\"category\":\"Network\",",
                "\"severity\":\"Medium\",",
                "\"summary\":\"VPN unavailable\",",
                "\"troubleshooting_steps\":[\"Check connectivity\"],",
                "\"escalation_required\":false,");
        for (String omission : omissions) {
            response.set(VALID.replace(omission, ""));
            assertThrows(AiServiceException.class, () -> client.analyse(DESCRIPTION), omission);
        }
        response.set(VALID.replace("\"source_document_ids\":[]", "\"ignored\":[]"));
        assertThrows(AiServiceException.class, () -> client.analyse(DESCRIPTION));
        response.set(VALID.replace("[\"Check connectivity\"]", "[null]"));
        assertThrows(AiServiceException.class, () -> client.analyse(DESCRIPTION));
        response.set(VALID.replace("\"analysis\":{", "\"analysis\":null,\"ignored\":{"));
        assertThrows(AiServiceException.class, () -> client.analyse(DESCRIPTION));
    }

    @Test
    void rejectsMalformedOrMismatchedResponsesWithoutLeakingContent() {
        for (String body : List.of(
                "not-json",
                VALID.replace("\"Network\"", "\"Invented\""),
                VALID.replace(DESCRIPTION, "different incident"),
                VALID.replace("\"escalation_required\":false", "\"escalation_required\":null"))) {
            response.set(body);
            var failure = assertThrows(AiServiceException.class, () -> client.analyse(DESCRIPTION));
            assertTrue(!failure.getMessage().contains(DESCRIPTION));
        }
        status.set(503);
        assertThrows(AiServiceException.class, () -> client.analyse(DESCRIPTION));
    }

    @Test
    void rejectsInvalidInputWithoutContactingPython() {
        for (String input : List.of("", "   ", "vpn", "x".repeat(2001))) {
            assertThrows(IllegalArgumentException.class, () -> client.analyse(input));
        }
        assertEquals(0, requests.get());
    }

    @Test
    void timesOutWithoutExposingIncidentContent() {
        delayMillis.set(500);
        var shortTimeoutClient = new PythonRagAnalysisClient(
                Validation.buildDefaultValidatorFactory().getValidator(),
                "http://127.0.0.1:" + server.getAddress().getPort(),
                Duration.ofSeconds(2), Duration.ofMillis(100));
        var failure = assertThrows(AiServiceException.class, () -> shortTimeoutClient.analyse(DESCRIPTION));
        assertTrue(!failure.getMessage().contains(DESCRIPTION));
    }

    @Test
    void rejectsWrongJsonTypesAndMissingEnvelope() {
        for (String body : List.of(
                VALID.replace("\"description\":\"Synthetic VPN incident\",", ""),
                VALID.replace("\"analysis\":{", "\"analysis\":null,\"ignored\":{"),
                VALID.replace("\"escalation_required\":false", "\"escalation_required\":\"false\""),
                VALID.replace("\"summary\":\"VPN unavailable\"", "\"summary\":123"),
                VALID.replace("\"troubleshooting_steps\":[\"Check connectivity\"]",
                        "\"troubleshooting_steps\":[1]"))) {
            response.set(body);
            assertThrows(AiServiceException.class, () -> client.analyse(DESCRIPTION), body);
        }
    }

    @Test
    void enforcesFieldAndListLimitsWhileAllowingBoundaries() {
        String steps = String.join(",", java.util.Collections.nCopies(50, "\"step\""));
        String ids = String.join(",", java.util.Collections.nCopies(50, "\"id\""));
        String boundary = VALID.replace("VPN unavailable", "s".repeat(4000))
                .replace("\"Check connectivity\"", "\"" + "t".repeat(2000) + "\"")
                .replace("\"source_document_ids\":[]", "\"source_document_ids\":[\"" + "i".repeat(256) + "\"]");
        response.set(boundary);
        assertEquals(4000, client.analyse(DESCRIPTION).summary().length());
        response.set(VALID.replace("\"Check connectivity\"", steps)
                .replace("\"source_document_ids\":[]", "\"source_document_ids\":[" + ids + "]"));
        assertEquals(50, client.analyse(DESCRIPTION).sourceDocumentIds().size());

        for (String oversized : List.of(
                VALID.replace("VPN unavailable", "s".repeat(4001)),
                VALID.replace("Check connectivity", "t".repeat(2001)),
                VALID.replace("\"Check connectivity\"", steps + ",\"extra\""),
                VALID.replace("\"source_document_ids\":[]", "\"source_document_ids\":[\"" + "i".repeat(257) + "\"]"),
                VALID.replace("\"source_document_ids\":[]", "\"source_document_ids\":[" + ids + ",\"extra\"]"))) {
            response.set(oversized);
            assertThrows(AiServiceException.class, () -> client.analyse(DESCRIPTION));
        }
    }

    @Test
    void rejectsOversizedBodiesWithAndWithoutContentLengthWithoutLeakingContent() {
        String marker = "SYNTHETIC_PRIVATE_MARKER";
        response.set(VALID.replace("VPN unavailable", marker + "x".repeat(65536)));
        for (int mode : List.of(0, 1)) {
            chunked.set(mode);
            var failure = assertThrows(AiServiceException.class, () -> client.analyse(DESCRIPTION));
            assertTrue(!failure.getMessage().contains(marker));
        }
    }
}
