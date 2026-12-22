package com.motadata.websession.modules.credentials.service;

import io.vertx.core.Future;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

/**
 * Methods that look up a single credential fail with 404 CREDENTIAL_NOT_FOUND when it
 * does not exist or belongs to another user.
 */
public interface CredentialService
{

    Future<JsonObject> create(Long userId, JsonObject payload);

    Future<JsonObject> get(Long userId, Long id);

    Future<JsonArray> list(Long userId);

    Future<JsonObject> update(Long userId, Long id, JsonObject payload);

    Future<Void> delete(Long userId, Long id);

    Future<String> decryptSecret(Long userId, Long id);
}
