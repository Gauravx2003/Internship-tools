package com.motadata.websession.modules.auth.repository;

import io.vertx.core.Future;
import io.vertx.core.json.JsonObject;

import java.util.Optional;

public interface UserRepository
{

    Future<Optional<JsonObject>> findByUsername(String username);

    /**
     * Creates a user. Fails with 409 USER_ALREADY_EXISTS when the username is taken.
     */
    Future<JsonObject> create(String username, String passwordHash);
}
