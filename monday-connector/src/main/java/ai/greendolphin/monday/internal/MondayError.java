package ai.greendolphin.monday.internal;

import org.mule.sdk.api.error.ErrorTypeDefinition;

import java.util.Optional;

/** MONDAY:AUTH, RATE_LIMIT, CLIENT, SERVER, CONNECTIVITY. */
public enum MondayError implements ErrorTypeDefinition<MondayError> {
    AUTH, RATE_LIMIT, CLIENT, SERVER, CONNECTIVITY;

    @Override
    public Optional<ErrorTypeDefinition<? extends Enum<?>>> getParent() {
        return Optional.empty();
    }
}
