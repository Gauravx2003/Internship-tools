package com.motadata.websession.modules.credentials.repository;

import com.motadata.websession.common.Constants;
import com.motadata.websession.common.util.DbUtil;
import io.vertx.core.Future;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.sqlclient.Pool;
import io.vertx.sqlclient.Row;
import io.vertx.sqlclient.Tuple;

import java.util.Optional;
import java.util.UUID;

public class PgCredentialRepository implements CredentialRepository
{

    private static final String COLUMNS = "id, name, username, auth_type, created_at, updated_at";

    private static final String INSERT = "INSERT INTO credentials (id, user_id, name, username, auth_type, encrypted_secret) "
        + "VALUES ($1, $2, $3, $4, $5, $6) RETURNING " + COLUMNS;

    private static final String FIND_BY_ID = "SELECT " + COLUMNS + " FROM credentials WHERE user_id = $1 AND id = $2";

    private static final String LIST_BY_USER = "SELECT " + COLUMNS + " FROM credentials WHERE user_id = $1 ORDER BY created_at DESC";

    private static final String UPDATE = "UPDATE credentials SET "
        + "name = COALESCE($3, name), "
        + "username = COALESCE($4, username), "
        + "auth_type = COALESCE($5, auth_type), "
        + "encrypted_secret = COALESCE($6, encrypted_secret), "
        + "updated_at = CURRENT_TIMESTAMP "
        + "WHERE user_id = $1 AND id = $2 RETURNING " + COLUMNS;

    private static final String DELETE = "DELETE FROM credentials WHERE user_id = $1 AND id = $2";

    private static final String FIND_SECRET = "SELECT encrypted_secret FROM credentials WHERE user_id = $1 AND id = $2";

    private final Pool pool;

    public PgCredentialRepository(Pool pool)
    {
        this.pool = pool;
    }

    @Override
    public Future<JsonObject> create(String userId, JsonObject credential)
    {
        Tuple params = Tuple.of(
            UUID.randomUUID().toString(),
            userId,
            credential.getString(Constants.NAME),
            credential.getString(Constants.USERNAME),
            credential.getString(Constants.AUTH_TYPE),
            credential.getString(Constants.ENCRYPTED_SECRET)
        );

        return pool.preparedQuery(INSERT)
            .execute(params)
            .map(rows -> mapRow(rows.iterator().next()));
    }

    @Override
    public Future<Optional<JsonObject>> findById(String userId, String id)
    {
        return pool.preparedQuery(FIND_BY_ID)
            .execute(Tuple.of(userId, id))
            .map(rows -> DbUtil.first(rows, this::mapRow));
    }

    @Override
    public Future<JsonArray> listByUserId(String userId)
    {
        return pool.preparedQuery(LIST_BY_USER)
            .execute(Tuple.of(userId))
            .map(rows -> DbUtil.all(rows, this::mapRow));
    }

    @Override
    public Future<Optional<JsonObject>> update(String userId, String id, JsonObject credential)
    {
        Tuple params = Tuple.of(
            userId,
            id,
            credential.getString(Constants.NAME),
            credential.getString(Constants.USERNAME),
            credential.getString(Constants.AUTH_TYPE),
            credential.getString(Constants.ENCRYPTED_SECRET)
        );

        return pool.preparedQuery(UPDATE)
            .execute(params)
            .map(rows -> DbUtil.first(rows, this::mapRow));
    }

    @Override
    public Future<Boolean> delete(String userId, String id)
    {
        return pool.preparedQuery(DELETE)
            .execute(Tuple.of(userId, id))
            .map(rows -> rows.rowCount() > 0);
    }

    @Override
    public Future<Optional<String>> findEncryptedSecret(String userId, String id)
    {
        return pool.preparedQuery(FIND_SECRET)
            .execute(Tuple.of(userId, id))
            .map(rows -> rows.size() == 0
                ? Optional.<String>empty()
                : Optional.of(rows.iterator().next().getString("encrypted_secret")));
    }

    private JsonObject mapRow(Row row)
    {
        return new JsonObject()
            .put(Constants.ID, row.getString("id"))
            .put(Constants.NAME, row.getString("name"))
            .put(Constants.USERNAME, row.getString("username"))
            .put(Constants.AUTH_TYPE, row.getString("auth_type"))
            .put(Constants.CREATED_AT, DbUtil.timestamp(row, "created_at"))
            .put(Constants.UPDATED_AT, DbUtil.timestamp(row, "updated_at"));
    }
}
