package com.motadata.websession.common.util;

import com.motadata.websession.common.Constants;
import com.motadata.websession.common.error.ApiException;
import com.motadata.websession.common.error.ErrorCodes;
import io.vertx.core.Future;
import io.vertx.core.http.HttpHeaders;
import io.vertx.core.json.DecodeException;
import io.vertx.core.json.Json;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.RoutingContext;

public final class HttpUtil
{

    private HttpUtil()
    {
    }

    public static void sendJson(RoutingContext ctx, int statusCode, Object body)
    {
        ctx.response()
            .putHeader(HttpHeaders.CONTENT_TYPE, Constants.CONTENT_TYPE_JSON)
            .setStatusCode(statusCode)
            .end(Json.encode(body));
    }

    /**
     * Sends the result of the future as JSON, or hands the failure to the central error handler.
     */
    public static <T> void respond(RoutingContext ctx, int statusCode, Future<T> future)
    {
        future
            .onSuccess(result -> sendJson(ctx, statusCode, result))
            .onFailure(ctx::fail);
    }

    /**
     * Returns the request body as JSON, or null when it is missing or not a JSON object.
     */
    public static JsonObject bodyAsJson(RoutingContext ctx)
    {
        try
        {
            return ctx.body().asJsonObject();
        }
        catch (DecodeException | ClassCastException exception)
        {
            return null;
        }
    }

    public static Long userId(RoutingContext ctx)
    {
        return ctx.get(Constants.CTX_USER_ID);
    }

  public static Long pathId(RoutingContext ctx)
  {
    String rawId = ctx.pathParam("id");

    try
    {
      long id = Long.parseLong(rawId);

      if (id <= 0)
      {
        throw new NumberFormatException();
      }

      return id;
    }
    catch (NumberFormatException e)
    {
      throw new ApiException(
        400,
        ErrorCodes.INVALID_REQUEST,
        "Invalid ID"
      );
    }
  }

    public static JsonObject message(String message)
    {
        return new JsonObject().put(Constants.MESSAGE, message);
    }
}
