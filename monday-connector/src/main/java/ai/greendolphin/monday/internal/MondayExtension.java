package ai.greendolphin.monday.internal;

import org.mule.sdk.api.annotation.Configurations;
import org.mule.sdk.api.annotation.Extension;
import org.mule.sdk.api.annotation.JavaVersionSupport;
import org.mule.sdk.api.annotation.dsl.xml.Xml;
import org.mule.sdk.api.annotation.error.ErrorTypes;
import org.mule.sdk.api.meta.JavaVersion;

/** Monday for Mule 4, by Green Dolphin Software. */
@JavaVersionSupport({JavaVersion.JAVA_17})
@Xml(prefix = "monday")
@Extension(name = "Green Dolphin connector for use with monday.com")
@Configurations(MondayConfiguration.class)
@ErrorTypes(MondayError.class)
public class MondayExtension {
}
