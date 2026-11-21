package com.motadata.websession.modules.auth.repository;

import com.motadata.websession.common.Constants;
import com.motadata.websession.common.error.ApiException;
import com.motadata.websession.common.error.ErrorCodes;
import com.motadata.websession.common.util.DbUtil;
import io.vertx.core.Future;
import io.vertx.core.json.JsonObject;
import io.vertx.pgclient.PgException;
import io.vertx.sqlclient.Pool;
import io.vertx.sqlclient.Row;
import io.vertx.sqlclient.Tuple;

import java.util.Optional;
import java.util.UUID;

public class PgUserRepository implements UserRepository
{

    private static final String UNIQUE_VIOLATION = "23505";

    private static final String COLUMNS = "id, username, password_hash, created_at";

    private static final String FIND_BY_USERNAME = "SELECT " + COLUMNS + " FROM users WHERE username = $1";

    private static final String INSERT = "INSERT INTO users (id, username, password_hash) VALUES ($1, $2, $3) RETURNING " + COLUMNS;

    private final Pool pool;

    public PgUserRepository(Pool pool)
    {
        this.pool = pool;
    }

    @Override
    public Future<Optional<JsonObject>> findByUsername(String username)
    {
        return pool.preparedQuery(FIND_BY_USERNAME)
            .execute(Tuple.of(username))
            .map(rows -> DbUtil.first(rows, this::mapRow));
    }

    @Override
    public Future<JsonObject> create(String username, String passwordHash)
    {
        return pool.preparedQuery(INSERT)
            .execute(Tuple.of(UUID.randomUUID().toString(), username, passwordHash))
            .map(rows -> mapRow(rows.iterator().next()))
            .recover(error ->
            {
                if (error instanceof PgException pgError && UNIQUE_VIOLATION.equals(pgError.getSqlState()))
                {
                    return Future.failedFuture(new ApiException(409, ErrorCodes.USER_ALREADY_EXISTS, "Username already exists"));
                }

                return Future.failedFuture(error);
            });
    }

    private JsonObject mapRow(Row row)
    {
        return new JsonObject()
            .put(Constants.ID, row.getString("id"))
            .put(Constants.USERNAME, row.getString("username"))
            .put(Constants.PASSWORD_HASH, row.getString("password_hash"))
            .put(Constants.CREATED_AT, DbUtil.timestamp(row, "created_at"));
    }
}
