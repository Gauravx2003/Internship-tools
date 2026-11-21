package com.motadata.websession.auth;

import com.motadata.websession.backend_vertx_service.MainVerticle;
import com.motadata.websession.common.Constants;
import com.motadata.websession.common.error.ErrorCodes;
import io.vertx.core.Vertx;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.client.WebClient;
import io.vertx.ext.web.client.WebClientOptions;
import io.vertx.junit5.VertxExtension;
import io.vertx.junit5.VertxTestContext;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * Needs a running PostgreSQL configured through .env.
 */
@ExtendWith(VertxExtension.class)
public class TestAuthIntegration
{

    private static final int PORT = 8888;

    private static final String HOST = "localhost";

    private WebClient client;

    @BeforeEach
    void setUp(Vertx vertx, VertxTestContext testContext)
    {
        client = WebClient.create(vertx, new WebClientOptions().setDefaultPort(PORT).setDefaultHost(HOST));

        vertx.deployVerticle(new MainVerticle())
            .onComplete(testContext.succeeding(id -> testContext.completeNow()));
    }

    @Test
    void testHealthCheck(VertxTestContext testContext)
    {
        client.get("/health")
            .send()
            .onComplete(testContext.succeeding(response -> testContext.verify(() ->
            {
                Assertions.assertEquals(200, response.statusCode());

                Assertions.assertEquals("UP", response.bodyAsJsonObject().getString("status"));

                testContext.completeNow();
            })));
    }

    @Test
    void testRegisterLoginMeLogout(VertxTestContext testContext)
    {
        String username = "testuser_" + System.currentTimeMillis();

        JsonObject credentials = new JsonObject()
            .put(Constants.USERNAME, username)
            .put(Constants.PASSWORD, "SecurePassword@123");

        JsonObject wrongCredentials = credentials.copy().put(Constants.PASSWORD, "WrongPassword!999");

        client.post("/api/v1/auth/register")
            .sendJsonObject(credentials)
            .compose(registerResponse ->
            {
                testContext.verify(() ->
                {
                    Assertions.assertEquals(201, registerResponse.statusCode());

                    Assertions.assertEquals(username, registerResponse.bodyAsJsonObject().getJsonObject(Constants.USER).getString(Constants.USERNAME));
                });

                return client.post("/api/v1/auth/register").sendJsonObject(credentials);
            })
            .compose(duplicateResponse ->
            {
                testContext.verify(() -> Assertions.assertEquals(409, duplicateResponse.statusCode()));

                return client.post("/api/v1/auth/login").sendJsonObject(wrongCredentials);
            })
            .compose(wrongLoginResponse ->
            {
                testContext.verify(() ->
                {
                    Assertions.assertEquals(401, wrongLoginResponse.statusCode());

                    Assertions.assertEquals(ErrorCodes.INVALID_CREDENTIALS.getCode(), wrongLoginResponse.bodyAsJsonObject().getJsonObject("error").getString("code"));
                });

                return client.post("/api/v1/auth/login").sendJsonObject(credentials);
            })
            .compose(loginResponse ->
            {
                String accessToken = loginResponse.bodyAsJsonObject().getString(Constants.ACCESS_TOKEN);

                testContext.verify(() ->
                {
                    Assertions.assertEquals(200, loginResponse.statusCode());

                    Assertions.assertNotNull(accessToken);

                    Assertions.assertTrue(loginResponse.getHeader("Set-Cookie").contains(Constants.AUTH_COOKIE_NAME));
                });

                return client.get("/api/v1/auth/me")
                    .putHeader("Authorization", Constants.BEARER_PREFIX + accessToken)
                    .send();
            })
            .compose(meResponse ->
            {
                testContext.verify(() ->
                {
                    Assertions.assertEquals(200, meResponse.statusCode());

                    Assertions.assertEquals(username, meResponse.bodyAsJsonObject().getJsonObject(Constants.USER).getString(Constants.USERNAME));
                });

                return client.post("/api/v1/auth/logout").send();
            })
            .onComplete(testContext.succeeding(logoutResponse -> testContext.verify(() ->
            {
                Assertions.assertEquals(200, logoutResponse.statusCode());

                testContext.completeNow();
            })));
    }

    @Test
    void testMeWithoutTokenIsUnauthorized(VertxTestContext testContext)
    {
        client.get("/api/v1/auth/me")
            .send()
            .onComplete(testContext.succeeding(response -> testContext.verify(() ->
            {
                Assertions.assertEquals(401, response.statusCode());

                testContext.completeNow();
            })));
    }
}
