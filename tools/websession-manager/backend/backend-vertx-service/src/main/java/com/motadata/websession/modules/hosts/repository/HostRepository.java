package com.motadata.websession.modules.hosts.repository;

import io.vertx.core.Future;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

import java.util.Optional;

/**
 * Every read returns the host together with its linked credential (id, name, username, auth.type) or null.
 */
public interface HostRepository
{

    Future<JsonObject> create(String userId, JsonObject host);

    Future<Optional<JsonObject>> findById(String userId, String id);

    Future<JsonArray> listByUserId(String userId);

    /**
     * Updates only the fields that are present (non-null) in the given host.
     */
    Future<Optional<JsonObject>> update(String userId, String id, JsonObject host);

    Future<Boolean> delete(String userId, String id);
}
