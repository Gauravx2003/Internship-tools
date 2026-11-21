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

    Future<JsonObject> create(String userId, JsonObject credential);

    Future<Optional<JsonObject>> findById(String userId, String id);

    Future<JsonArray> listByUserId(String userId);

    /**
     * Updates only the fields that are present (non-null) in the given credential.
     */
    Future<Optional<JsonObject>> update(String userId, String id, JsonObject credential);

    Future<Boolean> delete(String userId, String id);

    Future<Optional<String>> findEncryptedSecret(String userId, String id);
}
