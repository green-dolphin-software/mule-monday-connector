package ai.greendolphin.monday.internal;

import org.mule.sdk.api.annotation.error.ErrorTypeProvider;
import org.mule.sdk.api.error.ErrorTypeDefinition;

import java.util.HashSet;
import java.util.Set;

/** Errors every Monday operation can raise. */
public class MondayErrors implements ErrorTypeProvider {
    @Override
    public Set<ErrorTypeDefinition> getErrorTypes() {
        Set<ErrorTypeDefinition> s = new HashSet<>();
        for (MondayError e : MondayError.values()) s.add(e);
        return s;
    }
}
