package org.hashtagcms.api.moduleloaders.config;

import java.util.Map;

/**
 * ENUM of Module Data Type.
 */
public enum ModuleDataType {

    CUSTOM("Custom"),
    SERVICELATER("ServiceLater"),
    STATIC("Static"),
    URLSERVICE("UrlService"),
    SERVICE("Service"),
    QUERYSERVICE("QueryService"),
    QUERY("Query");

    private String type;

    private static final Map<String, ModuleDataType> map = Map.of(
            "Custom", CUSTOM,
            "Query", QUERY,
            "ServiceLater", SERVICELATER,
            "Static", STATIC,
            "UrlService", URLSERVICE,
            "Service", SERVICE,
            "QueryService", QUERYSERVICE
    );

    ModuleDataType(String type) {
        this.type = type;
    }

    /**
     * @param value - data type of module loader.
     * @return Corresponding ENUM.
     */
    public static ModuleDataType fromValue(final String value) {
        if (map.containsKey(value)) {
            return map.get(value);
        }

        throw new IllegalArgumentException(String.format("No module loader with type %s registered.", value));
    }
}
