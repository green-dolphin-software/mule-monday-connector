package com.greendolphin.monday;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Real monday.com test. Runs only when GD_MONDAY_TOKEN is set; otherwise skipped. It creates its own board and deletes it
 * at the end. The token is never printed.
 */
class MondayLiveIT {
    private final ObjectMapper json = new ObjectMapper();

    private MondayClient live() {
        String t = System.getenv("GD_MONDAY_TOKEN");
        Assumptions.assumeTrue(t != null && !t.isBlank(), "no live monday.com token");
        return new MondayClient(null, t);
    }

    @Test
    void everyOperationOnATemporaryBoard() throws Exception {
        MondayClient c = live();
        assertTrue(json.readTree(c.me()).path("me").hasNonNull("id"));
        JsonNode made = json.readTree(c.graphql("mutation { create_board(board_name: \"GD Mule connector test (temporary)\", board_kind: public, empty: true) { id } }", null));
        String board = made.path("create_board").path("id").asText();
        assertFalse(board.isBlank());
        try {
            String col = json.readTree(c.graphql("mutation($b: ID!) { create_column(board_id: $b, title: \"Note\", column_type: text) { id } }",
                    "{\"b\":\"" + board + "\"}")).path("create_column").path("id").asText();
            Set<String> created = new HashSet<>();
            for (int i = 1; i <= 5; i++) {
                created.add(json.readTree(c.createItem(board, "record " + i, "{\"" + col + "\":\"value " + i + "\"}")).path("create_item").path("id").asText());
            }
            assertEquals(5, created.size());
            // count that every record and its value arrived, across pages
            Set<String> seen = new HashSet<>();
            int values = 0;
            JsonNode page = json.readTree(c.listItems(board, 2)).path("boards").get(0).path("items_page");
            int pages = 0;
            while (true) {
                pages++;
                for (JsonNode it : page.path("items")) {
                    seen.add(it.path("id").asText());
                    for (JsonNode cv : it.path("column_values")) {
                        if (cv.path("id").asText().equals(col) && cv.path("text").asText().startsWith("value ")) values++;
                    }
                }
                if (page.path("cursor").isNull() || page.path("cursor").asText().isEmpty() || pages > 10) break;
                page = json.readTree(c.nextItems(page.path("cursor").asText(), 2)).path("next_items_page");
            }
            assertEquals(created, seen);
            assertEquals(5, values);
            assertTrue(pages >= 3);
            String first = created.iterator().next();
            c.updateItem(board, first, "{\"" + col + "\":\"changed\"}");
            assertTrue(c.getItem(first).contains("changed"));
            assertTrue(json.readTree(c.addUpdate(first, "test update")).path("create_update").hasNonNull("id"));
            assertTrue(c.archiveItem(first).contains(first));
            String second = created.stream().filter(x -> !x.equals(first)).findFirst().orElseThrow();
            assertTrue(c.deleteItem(second).contains(second));
            assertTrue(c.listBoards(100, 1).contains("boards"));
        } finally {
            c.graphql("mutation($b: ID!) { delete_board(board_id: $b) { id } }", "{\"b\":\"" + board + "\"}");
        }
    }

    @Test
    void badTokenIsAnAuthError() {
        live();
        MondayException e = assertThrows(MondayException.class, () -> new MondayClient(null, "TEST-NOT-A-TOKEN").me());
        assertEquals(MondayException.Kind.AUTH, e.kind());
        assertFalse(e.getMessage().contains("TEST-NOT-A-TOKEN"));
    }
}
