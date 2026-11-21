package com.motadata.websession.middleware;

import com.motadata.websession.common.Constants;
import com.motadata.websession.modules.auth.service.AuthService;
import io.vertx.core.Handler;
import io.vertx.core.http.Cookie;
import io.vertx.core.http.HttpHeaders;
import io.vertx.ext.web.RoutingContext;

/**
 * Authenticates the request with the access token from the "Authorization: Bearer" header or the auth cookie,
 * then stores the user and user id in the routing context.
 */
public class SessionAuthMiddleware implements Handler<RoutingContext>
{

    private final AuthService authService;

    public SessionAuthMiddleware(AuthService authService)
    {
        this.authService = authService;
    }

    @Override
    public void handle(RoutingContext ctx)
    {
        authService.authenticate(extractAccessToken(ctx))
            .onSuccess(user ->
            {
                ctx.put(Constants.CTX_USER, user);

                ctx.put(Constants.CTX_USER_ID, user.getString(Constants.ID));

                ctx.next();
            })
            .onFailure(ctx::fail);
    }

    private static String extractAccessToken(RoutingContext ctx)
    {
        String authorization = ctx.request().getHeader(HttpHeaders.AUTHORIZATION);

        if (authorization != null && authorization.regionMatches(true, 0, Constants.BEARER_PREFIX, 0, Constants.BEARER_PREFIX.length()))
        {
            return authorization.substring(Constants.BEARER_PREFIX.length()).trim();
        }

        Cookie cookie = ctx.request().getCookie(Constants.AUTH_COOKIE_NAME);

        return cookie != null ? cookie.getValue() : null;
    }
}
