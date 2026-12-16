package ai.greendolphin.monday.internal;

import org.mule.sdk.api.annotation.Operations;
import org.mule.sdk.api.annotation.connectivity.ConnectionProviders;

/** Global configuration: one Monday connection plus the operations. */
@Operations(MondayOperations.class)
@ConnectionProviders(MondayConnectionProvider.class)
public class MondayConfiguration {
}
