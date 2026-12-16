package com.greendolphin.monday;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Small monday.com GraphQL client: boards, items, updates and any other query. Every method returns the "data" object of
 * Monday's reply as JSON text. User values always travel as GraphQL variables, never spliced into the query text.
 * By Green Dolphin Software.
 */
public class MondayClient {
    public static final String DEFAULT_BASE_URL = "https://api.monday.com/v2";
    /** monday.com API version sent on every call unless another one is configured. */
    public static final String DEFAULT_API_VERSION = "2026-10";
    private static final Pattern API_VERSION = Pattern.compile("[0-9]{4}-(01|04|07|10)");
    private static final Pattern ID = Pattern.compile("[0-9]{1,20}");
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .setNodeFactory(JsonNodeFactory.withExactBigDecimals(true));

    /** Replies are read with exact decimals, so numbers go back to the caller as monday.com sent them. */
    private static final ObjectMapper REPLY = new ObjectMapper()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .setNodeFactory(JsonNodeFactory.withExactBigDecimals(true));

    static final String ITEM_FIELDS = "id name state created_at updated_at board { id } column_values { id type text value }";

    private final String url;
    private final String authorization;
    private final String apiVersion;
    private Duration callTimeout = Duration.ofSeconds(60);
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public MondayClient(String baseUrl, String token) {
        this(baseUrl, token, (String) null);
    }

    /** @param apiVersion monday.com API version such as 2026-10; null or blank means {@link #DEFAULT_API_VERSION}. */
    public MondayClient(String baseUrl, String token, String apiVersion) {
        String version = apiVersion == null || apiVersion.isBlank() ? DEFAULT_API_VERSION : apiVersion.strip();
        if (!API_VERSION.matcher(version).matches()) throw bad("API version must look like 2026-10 (month 01, 04, 07 or 10)");
        this.apiVersion = version;
        String b = baseUrl == null || baseUrl.isBlank() ? DEFAULT_BASE_URL : baseUrl.strip();
        checkBaseUrl(b);
        this.url = b;
        String t = checkToken(token);
        this.authorization = t;
    }

    /** @param callTimeout limit for one call, including reading the reply body */
    MondayClient(String baseUrl, String token, Duration callTimeout) {
        this(baseUrl, token);
        this.callTimeout = callTimeout;
    }

    static String checkToken(String t) {
        String v = t == null ? "" : t.strip();
        if (v.isEmpty()) throw new MondayException(MondayException.Kind.CLIENT, 0, "API key is missing");
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            if (c < 0x21 || c > 0x7E) throw new MondayException(MondayException.Kind.CLIENT, 0, "API key has an invalid character (only printable ASCII is allowed)");
        }
        return v;
    }

    /** Only https is accepted (the key is sent on every call); plain http only for localhost testing. */
    static void checkBaseUrl(String b) {
        if (b.indexOf('?') >= 0 || b.indexOf('#') >= 0) {
            throw new MondayException(MondayException.Kind.CLIENT, 0, "Base URL must not contain ? or #");
        }
        URI u;
        try { u = URI.create(b); } catch (IllegalArgumentException e) {
            throw new MondayException(MondayException.Kind.CLIENT, 0, "Invalid base URL");
        }
        String scheme = u.getScheme() == null ? "" : u.getScheme().toLowerCase(Locale.ROOT);
        String host = u.getHost() == null ? "" : u.getHost().toLowerCase(Locale.ROOT);
        boolean local = host.equals("localhost") || host.equals("127.0.0.1") || host.equals("[::1]");
        if (u.getUserInfo() != null || host.isEmpty() || !(scheme.equals("https") || (scheme.equals("http") && local))) {
            throw new MondayException(MondayException.Kind.CLIENT, 0, "Base URL must be https (http only for localhost)");
        }
    }

    private static String id(String v, String what) {
        if (v == null || !ID.matcher(v).matches()) throw new MondayException(MondayException.Kind.CLIENT, 0, "Invalid " + what);
        return v;
    }

    private static ObjectNode object(String json, String message) {
        try {
            JsonNode n = MAPPER.readTree(json == null || json.isBlank() ? "{}" : json);
            if (n == null || !n.isObject()) throw new MondayException(MondayException.Kind.CLIENT, 0, message);
            return (ObjectNode) n;
        } catch (JsonProcessingException e) {
            throw new MondayException(MondayException.Kind.CLIENT, 0, message);
        }
    }

    /** The user the token belongs to. */
    public String me() {
        return run("query { me { id name } }", null);
    }

    public String listBoards(Integer limit, Integer page) {
        ObjectNode v = MAPPER.createObjectNode();
        v.put("limit", clamp(limit));
        v.put("page", page == null ? 1 : Math.max(1, page));
        return run("query($limit: Int, $page: Int) { boards(limit: $limit, page: $page) { id name state } }", v);
    }

    /** One page of a board's items. Pass the returned cursor to {@link #nextItems} for the next page. */
    public String listItems(String boardId, Integer limit) {
        ObjectNode v = MAPPER.createObjectNode();
        v.putArray("ids").add(id(boardId, "board id"));
        v.put("limit", clamp(limit));
        return run("query($ids: [ID!], $limit: Int!) { boards(ids: $ids) { items_page(limit: $limit) { cursor items { " + ITEM_FIELDS + " } } } }", v);
    }

    public String nextItems(String cursor, Integer limit) {
        if (cursor == null || cursor.isBlank()) throw bad("Cursor is empty");
        ObjectNode v = MAPPER.createObjectNode();
        v.put("cursor", cursor);
        v.put("limit", clamp(limit));
        return run("query($cursor: String!, $limit: Int!) { next_items_page(cursor: $cursor, limit: $limit) { cursor items { " + ITEM_FIELDS + " } } }", v);
    }

    public String getItem(String itemId) {
        ObjectNode v = MAPPER.createObjectNode();
        v.putArray("ids").add(id(itemId, "item id"));
        return run("query($ids: [ID!]) { items(ids: $ids) { " + ITEM_FIELDS + " } }", v);
    }

    /** {@code columnValuesJson} is monday.com's column values JSON object, or null. */
    public String createItem(String boardId, String name, String columnValuesJson) {
        ObjectNode v = MAPPER.createObjectNode();
        v.put("board", id(boardId, "board id"));
        if (name == null || name.isBlank()) throw bad("Item name is empty");
        v.put("name", name);
        if (columnValuesJson != null && !columnValuesJson.isBlank()) v.put("values", object(columnValuesJson, "Column values must be a JSON object").toString());
        return run("mutation($board: ID!, $name: String!, $values: JSON) { create_item(board_id: $board, item_name: $name, column_values: $values) { " + ITEM_FIELDS + " } }", v);
    }

    public String updateItem(String boardId, String itemId, String columnValuesJson) {
        ObjectNode v = MAPPER.createObjectNode();
        v.put("board", id(boardId, "board id"));
        v.put("item", id(itemId, "item id"));
        if (columnValuesJson == null || columnValuesJson.isBlank()) throw bad("Column values must be a JSON object");
        v.put("values", object(columnValuesJson, "Column values must be a JSON object").toString());
        return run("mutation($board: ID!, $item: ID!, $values: JSON!) { change_multiple_column_values(board_id: $board, item_id: $item, column_values: $values) { " + ITEM_FIELDS + " } }", v);
    }

    /** Posts an update (a comment) on an item. */
    public String addUpdate(String itemId, String body) {
        if (body == null || body.isBlank()) throw bad("Update body is empty");
        ObjectNode v = MAPPER.createObjectNode();
        v.put("item", id(itemId, "item id"));
        v.put("body", body);
        return run("mutation($item: ID!, $body: String!) { create_update(item_id: $item, body: $body) { id } }", v);
    }

    public String archiveItem(String itemId) {
        ObjectNode v = MAPPER.createObjectNode();
        v.put("item", id(itemId, "item id"));
        return run("mutation($item: ID!) { archive_item(item_id: $item) { id state } }", v);
    }

    public String deleteItem(String itemId) {
        ObjectNode v = MAPPER.createObjectNode();
        v.put("item", id(itemId, "item id"));
        return run("mutation($item: ID!) { delete_item(item_id: $item) { id state } }", v);
    }

    private static int clamp(Integer limit) {
        return limit == null ? 25 : Math.max(1, Math.min(limit, 500));
    }

    private static MondayException bad(String m) {
        return new MondayException(MondayException.Kind.CLIENT, 0, m);
    }

    /** Any GraphQL query or mutation; {@code variablesJson} is a JSON object or null. */
    public String graphql(String query, String variablesJson) {
        if (query == null || query.isBlank() || query.length() > 20_000) throw new MondayException(MondayException.Kind.CLIENT, 0, "Query must be 1 to 20000 characters");
        return run(query, variablesJson == null || variablesJson.isBlank() ? null : object(variablesJson, "Variables must be a JSON object"));
    }

    private String run(String query, ObjectNode variables) {
        ObjectNode body = MAPPER.createObjectNode();
        body.put("query", query);
        if (variables != null) body.set("variables", variables);
        HttpResponse<String> resp;
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(callTimeout)
                    .header("Authorization", authorization).header("API-Version", this.apiVersion).header("Content-Type", "application/json").header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(MAPPER.writeValueAsString(body))).build();
            // The request timeout stops counting once headers arrive, so the whole call, body included, is limited here.
            CompletableFuture<HttpResponse<String>> call = http.sendAsync(req, HttpResponse.BodyHandlers.ofString());
            try {
                resp = call.get(callTimeout.toMillis(), TimeUnit.MILLISECONDS);
            } catch (TimeoutException | InterruptedException e) {
                call.cancel(true);
                if (e instanceof InterruptedException) throw (InterruptedException) e;
                throw new MondayException(MondayException.Kind.IO, -1, "Monday request timed out");
            }
        } catch (IllegalArgumentException | JsonProcessingException e) {
            throw new MondayException(MondayException.Kind.CLIENT, 0, "Monday request could not be built");
        } catch (ExecutionException e) {
            throw new MondayException(MondayException.Kind.IO, -1, "Monday request failed: " + e.getCause().getClass().getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new MondayException(MondayException.Kind.IO, -1, "Monday request interrupted");
        }
        int s = resp.statusCode();
        JsonNode root = null;
        try { root = REPLY.readTree(resp.body()); } catch (Exception ignored) { /* not JSON */ }
        String code = null;
        if (root != null && root.path("errors").isArray() && root.path("errors").size() > 0) {
            String c = root.path("errors").get(0).path("extensions").path("code").asText(null);
            if (c == null) c = root.path("errors").get(0).path("extensions").path("error_code").asText(null);
            if (c != null && c.matches("[A-Za-z_]{1,60}")) code = c.toUpperCase(Locale.ROOT);
        }
        boolean topLevelError = root != null && root.hasNonNull("error_code");
        if (topLevelError && code == null) {
            // Older monday.com error shape: {"error_code": "...", "error_message": "..."}. Only the code is kept.
            String c = root.path("error_code").asText("");
            code = c.matches("[A-Za-z_]{1,60}") ? c.toUpperCase(Locale.ROOT) : "UNKNOWN";
        }
        if (s == 429 || (code != null && (code.contains("RATE_LIMIT") || code.contains("COMPLEXITY") || code.contains("BUDGET_EXHAUSTED") || code.contains("DAILY_LIMIT") || code.contains("CONCURRENCY")))) throw new MondayException(MondayException.Kind.RATE_LIMIT, s, "Monday rate limit reached (HTTP " + s + ")", code);
        if (s == 401 || s == 403 || (code != null && (code.contains("AUTHENTICATED") || code.contains("AUTHENTICATION") || code.contains("UNAUTHORIZED") || code.contains("FORBIDDEN")))) {
            throw new MondayException(MondayException.Kind.AUTH, s, "Monday rejected the credentials (HTTP " + s + ")", code);
        }
        if (s >= 500) throw new MondayException(MondayException.Kind.SERVER, s, "Monday returned HTTP " + s, code);
        if (s < 200 || s >= 300 || code != null || (root != null && root.path("errors").isArray() && root.path("errors").size() > 0)) {
            throw new MondayException(MondayException.Kind.CLIENT, s, "Monday returned an error (HTTP " + s + (code == null ? "" : ", " + code) + ")", code);
        }
        if (root == null || !root.has("data")) throw new MondayException(MondayException.Kind.SERVER, s, "Monday reply had no data");
        return root.get("data").toString();
    }
}
