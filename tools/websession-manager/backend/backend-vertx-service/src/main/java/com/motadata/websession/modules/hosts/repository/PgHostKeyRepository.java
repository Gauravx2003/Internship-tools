package com.motadata.websession.modules.hosts.repository;

import com.motadata.websession.common.util.DbUtil;
import io.vertx.core.Future;
import io.vertx.core.json.JsonObject;
import io.vertx.sqlclient.Pool;
import io.vertx.sqlclient.Row;
import io.vertx.sqlclient.RowIterator;
import io.vertx.sqlclient.Tuple;

import java.util.Optional;


public class PgHostKeyRepository
{

  private final Pool pool;

  private static final String FIND = """
    SELECT algorithm,fingerprint FROM trusted_host_keys
    WHERE user_id = $1 AND host = $2 AND port=$3
    """;

  private static final String INSERT = """
    INSERT INTO trusted_host_keys
    (user_id, host, port, algorithm, fingerprint)
    VALUES ($1, $2, $3, $4, $5)
    ON CONFLICT (user_id,host, port) DO NOTHING
    """;

  public PgHostKeyRepository(Pool pool)
  {

    this.pool = pool;
  }

  public Future<Optional<JsonObject>> find(Long userId, String host, int port)
  {

    return pool.preparedQuery(FIND)
      .execute(Tuple.of(userId, host, port))
      .map(rows -> DbUtil.first(rows, row -> new JsonObject()
        .put("algorithm", row.getString("algorithm"))
        .put("fingerprint", row.getString("fingerprint"))));
  }

  public Future<Boolean> trust(Long userId, String host, int port, String algorithm, String fingerprint)
  {

    return pool.preparedQuery(INSERT)
      .execute(Tuple.of(
        userId, host, port, algorithm, fingerprint))
      .map(rows -> rows.rowCount() > 0);
  }

}
