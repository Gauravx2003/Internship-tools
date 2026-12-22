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

    Future<JsonObject> create(Long userId, JsonObject host);

    Future<Optional<JsonObject>> findById(Long userId, Long id);

    Future<JsonArray> listByUserId(Long userId);

    /**
     * Updates only the fields that are present (non-null) in the given host.
     */
    Future<Optional<JsonObject>> update(Long userId, Long id, JsonObject host);

    Future<Boolean> delete(Long userId, Long id);
}
