package ai.greendolphin.monday.internal;

import com.greendolphin.monday.MondayClient;

/** Holds the Monday client for one connection. */
public final class MondayConnection {
    private final MondayClient client;

    public MondayConnection(MondayClient client) {
        this.client = client;
    }

    public MondayClient client() {
        return client;
    }
}
