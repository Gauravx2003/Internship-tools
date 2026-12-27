package com.motadata.websession.modules.auth.handler;

import com.motadata.websession.common.Constants;
import com.motadata.websession.common.util.HttpUtil;
import com.motadata.websession.config.AppConfig;
import com.motadata.websession.modules.auth.service.AuthService;
import io.vertx.core.http.Cookie;
import io.vertx.core.http.CookieSameSite;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.RoutingContext;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

public class AuthHandler
{

    private final AuthService authService;

    private final AppConfig config;

    public AuthHandler(AuthService authService, AppConfig config)
    {
        this.authService = authService;

        this.config = config;
    }

    public void handleRegister(RoutingContext ctx)
    {
//        HttpUtil.respond(ctx, 201, authService.register(HttpUtil.bodyAsJson(ctx))
//            .map(user -> new JsonObject().put(Constants.USER, user)));

        JsonObject payload = HttpUtil.bodyAsJson(ctx);

        authService.register(payload)
          .map(user -> new JsonObject().put(Constants.USER,user))
          .onSuccess(result->HttpUtil.sendJson(ctx,201,result))
          .onFailure(ctx::fail);
    }

    public void handleLogin(RoutingContext ctx)
    {
        authService.login(HttpUtil.bodyAsJson(ctx))
            .onSuccess(result ->
            {
                sendAuthResponse(ctx, result);
            })
            .onFailure(ctx::fail);
    }

    public void handleMe(RoutingContext ctx)
    {
        HttpUtil.sendJson(ctx, 200, new JsonObject().put(Constants.USER, ctx.get(Constants.CTX_USER)));
    }

    public void handleRefresh(RoutingContext ctx)
    {
      Cookie cookie = ctx.request().getCookie(Constants.REFRESH_COOKIE_NAME);

      String refreshToken = cookie != null ? cookie.getValue() : null;

      authService.refresh(refreshToken)
        .onSuccess(result ->
          {
            sendAuthResponse(ctx, result);
          })
        .onFailure(ctx::fail);
    }

    /**
     * Access tokens are stateless, so logout only clears the cookie.
     * A copied token stays valid until it expires on its own.
     */
    public void handleLogout(RoutingContext ctx)
    {
        Cookie cookie = ctx.request().getCookie(Constants.REFRESH_COOKIE_NAME);



        String refreshToken = cookie != null ? cookie.getValue() : null;


        authService.logout(refreshToken)
          .onSuccess(result->{
            ctx.response().addCookie(authCookie("",0));

            ctx.response().addCookie(refreshCookie("",0));

            HttpUtil.sendJson(ctx, 200, HttpUtil.message("Logged Out Successfully"));
          })
          .onFailure(ctx::fail);
    }

    private Cookie authCookie(String value, long maxAgeSeconds)
    {
        return Cookie.cookie(Constants.AUTH_COOKIE_NAME, value)
            .setPath("/")
            .setHttpOnly(true)
            .setSameSite(CookieSameSite.STRICT)
            .setSecure(config.isCookieSecure())
            .setMaxAge(maxAgeSeconds);
    }


   private Cookie refreshCookie(
    String value,
    long maxAgeSeconds)
   {
    return Cookie.cookie(
        Constants.REFRESH_COOKIE_NAME,
        value
      )
      .setPath("/api/v1/auth")
      .setHttpOnly(true)
      .setSameSite(CookieSameSite.STRICT)
      .setSecure(config.isCookieSecure())
      .setMaxAge(maxAgeSeconds);
  }

  private void sendAuthResponse(
    RoutingContext ctx,
    JsonObject result)
  {
    long accessMaxAge =
      config.getAccessTokenTtlMinutes() * 60L;

    OffsetDateTime refreshExpiry =
      OffsetDateTime.parse(
        result.getString(Constants.EXPIRES_AT)
      );

    long refreshMaxAge = Math.max(
      0,
      Duration.between(
        OffsetDateTime.now(ZoneOffset.UTC),
        refreshExpiry
      ).getSeconds()
    );

    ctx.response().addCookie(
      authCookie(
        result.getString(Constants.ACCESS_TOKEN),
        accessMaxAge
      )
    );

    ctx.response().addCookie(
      refreshCookie(
        result.getString(Constants.REFRESH_TOKEN),
        refreshMaxAge
      )
    );

    JsonObject response = result.copy();

    response.remove(Constants.REFRESH_TOKEN);
    response.remove(Constants.EXPIRES_AT);

    ctx.response().putHeader(
      "Cache-Control", "no-store"
    );

    HttpUtil.sendJson(ctx, 200, response);
  }
}
