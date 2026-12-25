package com.motadata.websession.modules.auth.repository;

import com.motadata.websession.common.Constants;
import com.motadata.websession.common.util.DbUtil;
import io.vertx.core.json.JsonObject;
import io.vertx.sqlclient.Pool;
import io.vertx.sqlclient.Row;
import io.vertx.sqlclient.Tuple;

import java.time.OffsetDateTime;
import java.util.Optional;
import io.vertx.core.Future;

public class PgRefreshTokenRepository implements RefreshTokenRepository
{

  private static final String INSERT = "INSERT INTO refresh_tokens "+"(user_id,token_hash,expires_at)"
    + "VALUES ($1,$2,$3)";

  private static final String ROTATE = "UPDATE refresh_tokens rt "+"SET token_hash = $2"
    + " FROM users u"
    + " WHERE rt.token_hash = $1"
    + " AND rt.expires_at > CURRENT_TIMESTAMP "
    + " AND rt.user_id = u.id"
    + " RETURNING u.id, u.username, u.created_at, "
    + "rt.expires_at";

  private static final String REVOKE = "DELETE FROM refresh_tokens where token_hash = $1";

  private static final String DELETE_EXPIRED = "DELETE from refresh_tokens WHERE expires_at <= CURRENT_TIMESTAMP";

  private final Pool pool;

  public PgRefreshTokenRepository(Pool pool)
  {
    this.pool = pool;
  }

  @Override
  public Future<Void> create(Long userId, String tokenHash, OffsetDateTime expirationTime)
  {

      return pool.preparedQuery(INSERT)
        .execute(Tuple.of(
          userId,
          tokenHash,
          expirationTime
        ))
        .mapEmpty();

  }

  @Override
  public Future<Optional<JsonObject>> rotate(String oldTokenHash, String newTokenHash)
  {

    return pool.preparedQuery(ROTATE)
      .execute(Tuple.of(
        oldTokenHash,
        newTokenHash
      ))
      .map(rows-> DbUtil.first(rows,this::mapRow));
  }

  @Override
  public Future<Void> revoke(String tokenHash)
  {

    return pool.preparedQuery(REVOKE)
      .execute(Tuple.of(tokenHash))
      .mapEmpty();

  }

  @Override
  public Future<Integer> deleteExpired()
  {

    return pool.preparedQuery(DELETE_EXPIRED)
      .execute()
      .map(rows -> rows.rowCount());
  }

  private JsonObject mapRow(Row row)
  {
    return new JsonObject()
      .put(Constants.ID, row.getLong(Constants.ID))
      .put(Constants.USERNAME, row.getString(Constants.USERNAME))
      .put(Constants.CREATED_AT, row.getLong(Constants.CREATED_AT))
      .put(Constants.EXPIRES_AT,row.getOffsetDateTime("expires_at").toString());
  }
}
