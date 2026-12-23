package com.motadata.websession.modules.auth.handler;

import com.motadata.websession.middleware.SessionAuthMiddleware;
import io.vertx.core.Vertx;
import io.vertx.ext.web.Router;

public class AuthRouter
{

    private final AuthHandler authHandler;

    private final SessionAuthMiddleware sessionAuthMiddleware;

    public AuthRouter(AuthHandler authHandler, SessionAuthMiddleware sessionAuthMiddleware)
    {
        this.authHandler = authHandler;

        this.sessionAuthMiddleware = sessionAuthMiddleware;
    }

    public Router create(Vertx vertx)
    {
        Router router = Router.router(vertx);

        router.post("/register").handler(authHandler::handleRegister);

        router.post("/login").handler(authHandler::handleLogin);

        router.post("/logout").handler(authHandler::handleLogout);

        router.post("/refresh").handler(authHandler::handleRefresh);

        router.get("/me").handler(sessionAuthMiddleware).handler(authHandler::handleMe);

        return router;
    }
}
