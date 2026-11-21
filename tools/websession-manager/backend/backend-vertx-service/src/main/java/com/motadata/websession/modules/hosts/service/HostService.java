package com.motadata.websession.modules.hosts.service;

import io.vertx.core.Future;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

/**
 * Methods that look up a single host fail with 404 HOST_NOT_FOUND when it does not exist
 * or belongs to another user.
 */
public interface HostService
{

    Future<JsonObject> create(String userId, JsonObject payload);

    Future<JsonObject> get(String userId, String id);

    Future<JsonArray> list(String userId);

    Future<JsonObject> update(String userId, String id, JsonObject payload);

    Future<Void> delete(String userId, String id);
}
