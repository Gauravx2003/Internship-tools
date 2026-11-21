package com.motadata.websession.modules.auth.handler;

import com.motadata.websession.common.Constants;
import com.motadata.websession.common.util.HttpUtil;
import com.motadata.websession.config.AppConfig;
import com.motadata.websession.modules.auth.service.AuthService;
import io.vertx.core.http.Cookie;
import io.vertx.core.http.CookieSameSite;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.RoutingContext;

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
        HttpUtil.respond(ctx, 201, authService.register(HttpUtil.bodyAsJson(ctx))
            .map(user -> new JsonObject().put(Constants.USER, user)));
    }

    public void handleLogin(RoutingContext ctx)
    {
        authService.login(HttpUtil.bodyAsJson(ctx))
            .onSuccess(result ->
            {
                long maxAgeSeconds = config.getAccessTokenTtlMinutes() * 60L;

                ctx.response().addCookie(authCookie(result.getString(Constants.ACCESS_TOKEN), maxAgeSeconds));

                HttpUtil.sendJson(ctx, 200, result);
            })
            .onFailure(ctx::fail);
    }

    public void handleMe(RoutingContext ctx)
    {
        HttpUtil.sendJson(ctx, 200, new JsonObject().put(Constants.USER, ctx.get(Constants.CTX_USER)));
    }

    /**
     * Access tokens are stateless, so logout only clears the cookie.
     * A copied token stays valid until it expires on its own.
     */
    public void handleLogout(RoutingContext ctx)
    {
        ctx.response().addCookie(authCookie("", 0));

        HttpUtil.sendJson(ctx, 200, HttpUtil.message("Logged out successfully"));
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
}
