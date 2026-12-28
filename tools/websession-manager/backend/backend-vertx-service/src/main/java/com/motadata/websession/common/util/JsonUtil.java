package com.motadata.websession.common.util;

import io.vertx.core.json.JsonObject;

public final class JsonUtil
{

    private JsonUtil()
    {
    }


    /**
     * Returns true when the given value is a positive integer or long.
     */
    public static boolean isPositiveId(Object value)
    {
        return (value instanceof Integer || value instanceof Long) && ((Number) value).longValue() > 0;
    }

    /**
     * Returns the positive Long value of the key, or null when missing or null.
     */
    public static Long optionalId(JsonObject json, String key)
    {
        Object value = json.getValue(key);

        if (value == null)
        {
            return null;
        }

        if(!(value instanceof Integer || value instanceof Long) || ((Number)value).longValue()<=0){
          throw new IllegalArgumentException("Invalid "+key);
        }

        if (!isPositiveId(value))
        {
            throw new IllegalArgumentException("Invalid " + key);
        }

        return ((Number) value).longValue();
    }
}
