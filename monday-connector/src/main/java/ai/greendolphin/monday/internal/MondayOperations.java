package ai.greendolphin.monday.internal;

import com.greendolphin.monday.MondayException;
import org.mule.sdk.api.annotation.error.Throws;
import org.mule.sdk.api.annotation.param.Connection;
import org.mule.sdk.api.annotation.param.MediaType;
import org.mule.sdk.api.annotation.param.Optional;
import org.mule.sdk.api.annotation.param.display.DisplayName;
import org.mule.sdk.api.exception.ModuleException;

import java.util.function.Supplier;

/** monday.com operations. Each returns the "data" object of the GraphQL reply as JSON. */
public class MondayOperations {

    @DisplayName("Get me")
    @Throws(MondayErrors.class)
    @MediaType(MediaType.APPLICATION_JSON)
    public String getMe(@Connection MondayConnection c) {
        return call(() -> c.client().me());
    }

    @DisplayName("List boards")
    @Throws(MondayErrors.class)
    @MediaType(MediaType.APPLICATION_JSON)
    public String listBoards(@Connection MondayConnection c, @Optional Integer limit, @Optional Integer page) {
        return call(() -> c.client().listBoards(limit, page));
    }

    @DisplayName("List items")
    @Throws(MondayErrors.class)
    @MediaType(MediaType.APPLICATION_JSON)
    public String listItems(@Connection MondayConnection c, String boardId, @Optional Integer limit) {
        return call(() -> c.client().listItems(boardId, limit));
    }

    @DisplayName("List next items")
    @Throws(MondayErrors.class)
    @MediaType(MediaType.APPLICATION_JSON)
    public String listNextItems(@Connection MondayConnection c, String cursor, @Optional Integer limit) {
        return call(() -> c.client().nextItems(cursor, limit));
    }

    @DisplayName("Get item")
    @Throws(MondayErrors.class)
    @MediaType(MediaType.APPLICATION_JSON)
    public String getItem(@Connection MondayConnection c, String itemId) {
        return call(() -> c.client().getItem(itemId));
    }

    @DisplayName("Create item")
    @Throws(MondayErrors.class)
    @MediaType(MediaType.APPLICATION_JSON)
    public String createItem(@Connection MondayConnection c, String boardId, String name, @Optional String columnValues) {
        return call(() -> c.client().createItem(boardId, name, columnValues));
    }

    @DisplayName("Update item")
    @Throws(MondayErrors.class)
    @MediaType(MediaType.APPLICATION_JSON)
    public String updateItem(@Connection MondayConnection c, String boardId, String itemId, String columnValues) {
        return call(() -> c.client().updateItem(boardId, itemId, columnValues));
    }

    @DisplayName("Add update")
    @Throws(MondayErrors.class)
    @MediaType(MediaType.APPLICATION_JSON)
    public String addUpdate(@Connection MondayConnection c, String itemId, String body) {
        return call(() -> c.client().addUpdate(itemId, body));
    }

    @DisplayName("Archive item")
    @Throws(MondayErrors.class)
    @MediaType(MediaType.APPLICATION_JSON)
    public String archiveItem(@Connection MondayConnection c, String itemId) {
        return call(() -> c.client().archiveItem(itemId));
    }

    @DisplayName("Delete item")
    @Throws(MondayErrors.class)
    @MediaType(MediaType.APPLICATION_JSON)
    public String deleteItem(@Connection MondayConnection c, String itemId) {
        return call(() -> c.client().deleteItem(itemId));
    }

    @DisplayName("Run GraphQL")
    @Throws(MondayErrors.class)
    @MediaType(MediaType.APPLICATION_JSON)
    public String runGraphql(@Connection MondayConnection c, String query, @Optional String variables) {
        return call(() -> c.client().graphql(query, variables));
    }

    private static String call(Supplier<String> op) {
        try {
            return op.get();
        } catch (MondayException e) {
            MondayError type;
            switch (e.kind()) {
                case AUTH: type = MondayError.AUTH; break;
                case RATE_LIMIT: type = MondayError.RATE_LIMIT; break;
                case CLIENT: type = MondayError.CLIENT; break;
                case SERVER: type = MondayError.SERVER; break;
                default: type = MondayError.CONNECTIVITY;
            }
            throw new ModuleException(e.getMessage(), type, e);
        }
    }
}
