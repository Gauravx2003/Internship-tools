package com.motadata.websession.modules.auth.service;

import io.vertx.core.Future;
import io.vertx.core.json.Json;
import io.vertx.core.json.JsonObject;

public interface AuthService
{

    /**
     * Registers a user from { username, password } and returns the public user.
     */
    Future<JsonObject> register(JsonObject payload);

    /**
     * Verifies { username, password } and returns { user, access.token }.
     */
    Future<JsonObject> login(JsonObject payload);

    /**
     * Verifies the access token (signature and expiry) and returns the user it belongs to.
     */
    Future<JsonObject> authenticate(String accessToken);

    Future<JsonObject> refresh(String refreshToken);

  Future<Void> logout(String refreshToken);
}
