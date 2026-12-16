package com.greendolphin.monday;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Local mock server only; invented key. Nothing here talks to Monday. */
class MondayClientTest {
    static final String KEY = "TEST-TOKEN-NOT-REAL";
    HttpServer server;
    String base;
    final List<String> seen = new ArrayList<>();
    final List<String> versions = new ArrayList<>();
    volatile int status = 200;
    volatile String reply = "{\"data\":{\"viewer\":{\"id\":\"u1\"}}}";

    @org.junit.jupiter.api.Test
    void aReplyThatStallsInTheBodyTimesOut() throws Exception {
        java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
        com.sun.net.httpserver.HttpServer stalled = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        stalled.createContext("/", ex -> {
            ex.getRequestBody().readAllBytes();
            ex.sendResponseHeaders(200, 1000);
            ex.getResponseBody().write("{".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            ex.getResponseBody().flush();
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            ex.close();
        });
        stalled.start();
        try {
            MondayClient c = new MondayClient("http://127.0.0.1:" + stalled.getAddress().getPort(), "stall-test-key", java.time.Duration.ofSeconds(2));
            MondayException e = org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(15), () ->
                    org.junit.jupiter.api.Assertions.assertThrows(MondayException.class, () -> c.me()));
            org.junit.jupiter.api.Assertions.assertEquals(MondayException.Kind.IO, e.kind());
            org.junit.jupiter.api.Assertions.assertNull(e.getCause());
            org.junit.jupiter.api.Assertions.assertTrue(e.getMessage().contains("timed out"));
        } finally {
            release.countDown();
            stalled.stop(0);
        }
    }

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort() + "/graphql";
    }

    @AfterEach
    void stop() { server.stop(0); }

    void handle(HttpExchange ex) throws IOException {
        String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        versions.add(ex.getRequestHeaders().getFirst("API-Version"));
        seen.add(ex.getRequestMethod() + " " + ex.getRequestURI() + " [" + ex.getRequestHeaders().getFirst("Authorization") + "] " + body);
        byte[] b = reply.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(status, b.length);
        ex.getResponseBody().write(b);
        ex.close();
    }

    MondayClient client() { return new MondayClient(base, KEY); }

    @Test
    void tokenIsSentAsIsAndDataIsReturned() {
        assertEquals("{\"viewer\":{\"id\":\"u1\"}}", client().me());
        assertTrue(seen.get(0).contains("[" + KEY + "]"), seen.get(0));
    }

    @Test
    void valuesTravelAsVariablesNotQueryText() {
        client().createItem("123", "Name with \"quotes\" } {", "{\"text\":\"x\"}");
        String sent = seen.get(0);
        assertTrue(sent.contains("\"name\":\"Name with \\\"quotes\\\" } {\""), sent);
        assertTrue(sent.contains("item_name: $name"), sent);
    }

    @Test
    void idsMustBeNumeric() {
        for (String bad : new String[]{"", "12a", "1 2", "1}", "../1", null}) {
            assertThrows(MondayException.class, () -> client().getItem(bad));
            assertThrows(MondayException.class, () -> client().deleteItem(bad));
            assertThrows(MondayException.class, () -> client().listItems(bad, 5));
        }
        assertTrue(seen.isEmpty());
    }

    @Test
    void inputsAreValidated() {
        MondayClient c = client();
        assertThrows(MondayException.class, () -> c.createItem("1", " ", null));
        assertThrows(MondayException.class, () -> c.updateItem("1", "2", "[1]"));
        assertThrows(MondayException.class, () -> c.updateItem("1", "2", "{\"a\":1,\"a\":2}"));
        assertThrows(MondayException.class, () -> c.addUpdate("1", " "));
        assertThrows(MondayException.class, () -> c.nextItems("", 5));
        assertThrows(MondayException.class, () -> c.graphql("", null));
        assertThrows(MondayException.class, () -> c.graphql("{ me { id } }", "[]"));
        assertTrue(seen.isEmpty());
    }

    @Test
    void pageSizeIsClamped() {
        client().listItems("77", 5000);
        assertTrue(seen.get(0).contains("\"limit\":500") && seen.get(0).contains("\"ids\":[\"77\"]"), seen.get(0));
    }

    @Test
    void errorsMapWithoutLeakingTextOrIds() {
        Object[][] cases = {{401, "{\"errors\":[{\"message\":\"must-not-leak\"}]}", MondayException.Kind.AUTH},
                {200, "{\"errors\":[{\"message\":\"must-not-leak\",\"extensions\":{\"code\":\"UNAUTHORIZED\"}}]}", MondayException.Kind.AUTH},
                {429, "{}", MondayException.Kind.RATE_LIMIT},
                {400, "{\"errors\":[{\"message\":\"must-not-leak\",\"extensions\":{\"code\":\"COMPLEXITY_BUDGET_EXHAUSTED\"}}]}", MondayException.Kind.RATE_LIMIT},
                {200, "{\"errors\":[{\"message\":\"must-not-leak\",\"extensions\":{\"code\":\"InvalidColumnIdException\"}}]}", MondayException.Kind.CLIENT},
                {400, "not json must-not-leak", MondayException.Kind.CLIENT},
                {502, "must-not-leak", MondayException.Kind.SERVER}};
        for (Object[] cs : cases) {
            status = (Integer) cs[0];
            reply = (String) cs[1];
            MondayException e = assertThrows(MondayException.class, () -> client().getItem("987654"));
            assertEquals(cs[2], e.kind(), reply);
            assertFalse(e.getMessage().contains("must-not-leak") || e.getMessage().contains("987654") || e.getMessage().contains(KEY));
        }
    }

    @Test
    void badKeysAndBaseUrlsAreRejectedWithoutLeaks() {
        for (String bad : new String[]{"abc\ndef", "k\u201Cey\u201D", "k ey", null, "  "}) {
            MondayException e = assertThrows(MondayException.class, () -> new MondayClient(base, bad));
            assertNull(e.getCause());
            for (String v : new String[]{"abc", "k"}) assertFalse(bad != null && bad.length() > 3 && e.getMessage().contains(bad.trim()));
        }
        new MondayClient(base, KEY + "\n").me();
        assertTrue(seen.get(0).contains("[" + KEY + "]"));
        for (String u : new String[]{"http://api.monday.com/v2", "ftp://x", "https://u:p@api.monday.com", "http://localhost.evil.com", "https://api.monday.com/v2?x=1", "https://api.monday.com/#f"}) {
            assertThrows(MondayException.class, () -> new MondayClient(u, KEY), u);
        }
        new MondayClient(null, KEY);
    }

    @Test
    void numbersAndDuplicateKeysInVariables() {
        client().graphql("mutation($v: Float) { x(v: $v) }", "{\"v\":12345678901234567.89}");
        assertTrue(seen.get(0).contains("12345678901234567.89"), seen.get(0));
    }

    @Test
    void numbersInTheReplyComeBackUnchanged() {
        reply = "{\"data\":{\"x\":12345678901234567.89,\"y\":1e400}}";
        String out = client().graphql("{ x y }", null);
        assertTrue(out.contains("12345678901234567.89"), out);
        assertFalse(out.contains("Infinity"), out);
    }

    @Test
    void topLevelErrorCodeRepliesAreMappedWithoutMessageText() {
        Object[][] cases = {{"UserUnauthorizedException", MondayException.Kind.AUTH},
                {"ComplexityException", MondayException.Kind.RATE_LIMIT},
                {"InvalidColumnIdException", MondayException.Kind.CLIENT}};
        for (Object[] cs : cases) {
            reply = "{\"error_code\":\"" + cs[0] + "\",\"error_message\":\"must-not-leak\"}";
            MondayException e = assertThrows(MondayException.class, () -> client().me());
            assertEquals(cs[1], e.kind(), reply);
            assertFalse(e.getMessage().contains("must-not-leak"));
        }
    }

    @Test
    void aFixedApiVersionIsSentAndCanBeChanged() {
        client().me();
        new MondayClient(base, KEY, "2027-01").me();
        assertEquals(List.of("2026-10", "2027-01"), versions);
        for (String bad : new String[]{"latest", "2026-10\nX: y", "2026-13", "26-10"}) {
            assertThrows(MondayException.class, () -> new MondayClient(base, KEY, bad), bad);
        }
    }

    @Test
    void dailyLimitAndConcurrencyAreRateLimitsEvenWithHttp200() {
        for (String code : new String[]{"DAILY_LIMIT_EXCEEDED", "maxConcurrencyExceeded"}) {
            for (String body : new String[]{"{\"errors\":[{\"message\":\"m\",\"extensions\":{\"code\":\"" + code + "\"}}]}",
                    "{\"error_code\":\"" + code + "\",\"error_message\":\"m\"}"}) {
                reply = body;
                assertEquals(MondayException.Kind.RATE_LIMIT, assertThrows(MondayException.class, () -> client().me()).kind(), body);
            }
        }
    }
}
