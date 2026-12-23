package com.motadata.websession.modules.auth.repository;

import io.vertx.core.Future;
import io.vertx.core.json.JsonObject;

import java.time.OffsetDateTime;
import java.util.Optional;


public interface RefreshTokenRepository
{

  Future<Void> create(Long userId, String tokenHash, OffsetDateTime expirationTime);

  Future<Optional<JsonObject>> rotate(String oldTokenHash, String newTokenHash);

  Future<Void> revoke(String tokenHash);

  Future<Integer> deleteExpired();


}
