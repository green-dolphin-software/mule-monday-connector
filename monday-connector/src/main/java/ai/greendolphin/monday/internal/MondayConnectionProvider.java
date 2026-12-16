package ai.greendolphin.monday.internal;

import com.greendolphin.monday.MondayClient;
import com.greendolphin.monday.MondayException;
import org.mule.runtime.api.connection.ConnectionException;
import org.mule.sdk.api.annotation.Alias;
import org.mule.sdk.api.annotation.param.Optional;
import org.mule.sdk.api.annotation.param.Parameter;
import org.mule.sdk.api.annotation.param.display.DisplayName;
import org.mule.sdk.api.annotation.semantics.security.Password;
import org.mule.sdk.api.connectivity.CachedConnectionProvider;
import org.mule.sdk.api.connectivity.ConnectionValidationResult;

/** Personal API token connection. By Green Dolphin Software. */
@Alias("api-token")
@DisplayName("API token")
public class MondayConnectionProvider implements CachedConnectionProvider<MondayConnection> {

    @Parameter
    @Password
    @DisplayName("API token")
    private String apiToken;

    @Parameter
    @Optional(defaultValue = "https://api.monday.com/v2")
    private String baseUrl;

    @Parameter
    @Optional(defaultValue = "2026-10")
    @DisplayName("API version")
    private String apiVersion;

    @Override
    public MondayConnection connect() throws ConnectionException {
        try {
            return new MondayConnection(new MondayClient(baseUrl, apiToken, apiVersion));
        } catch (MondayException e) {
            throw new ConnectionException(e.getMessage());
        }
    }

    @Override
    public void disconnect(MondayConnection connection) {
        // nothing to close
    }

    @Override
    public ConnectionValidationResult validate(MondayConnection connection) {
        try {
            connection.client().me();
            return ConnectionValidationResult.success();
        } catch (MondayException e) {
            return ConnectionValidationResult.failure("Monday check failed (HTTP " + e.status() + ")", new Exception("Monday check failed"));
        }
    }
}
