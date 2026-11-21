package com.motadata.websession.common.util;

import io.vertx.core.json.JsonObject;

public final class JsonUtil
{

    private JsonUtil()
    {
    }

    /**
     * Returns the trimmed string value of the key, or null when it is missing or blank.
     */
    public static String trimmed(JsonObject json, String key)
    {
        String value = json.getString(key);

        if (value == null || value.isBlank())
        {
            return null;
        }

        return value.trim();
    }
}
