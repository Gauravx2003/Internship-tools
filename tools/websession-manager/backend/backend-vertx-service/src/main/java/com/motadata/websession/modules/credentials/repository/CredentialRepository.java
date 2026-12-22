package com.motadata.websession.modules.credentials.repository;

import io.vertx.core.Future;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

import java.util.Optional;

/**
 * Every read returns the public view of a credential. The encrypted secret is only
 * returned by findEncryptedSecret.
 */
public interface CredentialRepository
{

    Future<JsonObject> create(Long userId, JsonObject credential);

    Future<Optional<JsonObject>> findById(Long userId, Long id);

    Future<JsonArray> listByUserId(Long userId);

    /**
     * Updates only the fields that are present (non-null) in the given credential.
     */
    Future<Optional<JsonObject>> update(Long userId, Long id, JsonObject credential);

    Future<Boolean> delete(Long userId, Long id);

    Future<Optional<String>> findEncryptedSecret(Long userId, Long id);
}
