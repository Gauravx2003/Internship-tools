package com.motadata.websession.modules.hosts.repository;

import com.motadata.websession.common.Constants;
import com.motadata.websession.common.util.DbUtil;
import io.vertx.core.Future;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.sqlclient.Pool;
import io.vertx.sqlclient.Row;
import io.vertx.sqlclient.Tuple;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public class PgHostRepository implements HostRepository
{

    /**
     * Selects a host plus its credential. Append the source of "h" (the hosts table or a CTE) and a WHERE clause.
     */
    private static final String SELECT = "SELECT h.id, h.name, h.address, h.port, h.color, h.tags, h.favorite, "
        + "h.post_connect_script, h.logging_enabled, h.agent_id, h.created_at, h.updated_at, h.credential_id, "
        + "c.name AS credential_name, c.username AS credential_username, c.auth_type AS credential_auth_type FROM ";

    private static final String JOIN_CREDENTIAL = " h LEFT JOIN credentials c ON c.id = h.credential_id ";

    private static final String FIND_BY_ID = SELECT + "hosts" + JOIN_CREDENTIAL + "WHERE h.user_id = $1 AND h.id = $2";

    private static final String LIST_BY_USER = SELECT + "hosts" + JOIN_CREDENTIAL + "WHERE h.user_id = $1 ORDER BY h.created_at DESC";

    private static final String INSERT = "WITH saved AS ("
        + "INSERT INTO hosts (id, user_id, name, address, port, credential_id, color, tags, favorite, "
        + "post_connect_script, logging_enabled, agent_id) "
        + "VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12) RETURNING *) "
        + SELECT + "saved" + JOIN_CREDENTIAL;

    private static final String UPDATE = "WITH saved AS ("
        + "UPDATE hosts SET "
        + "name = COALESCE($3, name), "
        + "address = COALESCE($4, address), "
        + "port = COALESCE($5, port), "
        + "credential_id = COALESCE($6, credential_id), "
        + "color = COALESCE($7, color), "
        + "tags = COALESCE($8, tags), "
        + "favorite = COALESCE($9, favorite), "
        + "post_connect_script = COALESCE($10, post_connect_script), "
        + "logging_enabled = COALESCE($11, logging_enabled), "
        + "agent_id = COALESCE($12, agent_id), "
        + "updated_at = CURRENT_TIMESTAMP "
        + "WHERE user_id = $1 AND id = $2 RETURNING *) "
        + SELECT + "saved" + JOIN_CREDENTIAL;

    private static final String DELETE = "DELETE FROM hosts WHERE user_id = $1 AND id = $2";

    private final Pool pool;

    public PgHostRepository(Pool pool)
    {
        this.pool = pool;
    }

    @Override
    public Future<JsonObject> create(String userId, JsonObject host)
    {
        Tuple params = Tuple.of(UUID.randomUUID().toString(), userId)
            .addValue(host.getString(Constants.NAME))
            .addValue(host.getString(Constants.ADDRESS))
            .addValue(Objects.requireNonNullElse(host.getInteger(Constants.PORT), Constants.DEFAULT_SSH_PORT))
            .addValue(host.getString(Constants.CREDENTIAL_ID))
            .addValue(host.getString(Constants.COLOR))
            .addValue(host.getString(Constants.TAGS))
            .addValue(Objects.requireNonNullElse(host.getBoolean(Constants.FAVORITE), false))
            .addValue(host.getString(Constants.POST_CONNECT_SCRIPT))
            .addValue(Objects.requireNonNullElse(host.getBoolean(Constants.LOGGING_ENABLED), false))
            .addValue(host.getString(Constants.AGENT_ID));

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
    public Future<Optional<JsonObject>> update(String userId, String id, JsonObject host)
    {
        Tuple params = Tuple.of(userId, id)
            .addValue(host.getString(Constants.NAME))
            .addValue(host.getString(Constants.ADDRESS))
            .addValue(host.getInteger(Constants.PORT))
            .addValue(host.getString(Constants.CREDENTIAL_ID))
            .addValue(host.getString(Constants.COLOR))
            .addValue(host.getString(Constants.TAGS))
            .addValue(host.getBoolean(Constants.FAVORITE))
            .addValue(host.getString(Constants.POST_CONNECT_SCRIPT))
            .addValue(host.getBoolean(Constants.LOGGING_ENABLED))
            .addValue(host.getString(Constants.AGENT_ID));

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

    private JsonObject mapRow(Row row)
    {
        String credentialId = row.getString("credential_id");

        JsonObject credential = credentialId == null ? null : new JsonObject()
            .put(Constants.ID, credentialId)
            .put(Constants.NAME, row.getString("credential_name"))
            .put(Constants.USERNAME, row.getString("credential_username"))
            .put(Constants.AUTH_TYPE, row.getString("credential_auth_type"));

        return new JsonObject()
            .put(Constants.ID, row.getString("id"))
            .put(Constants.NAME, row.getString("name"))
            .put(Constants.ADDRESS, row.getString("address"))
            .put(Constants.PORT, row.getInteger("port"))
            .put(Constants.CREDENTIAL, credential)
            .put(Constants.COLOR, row.getString("color"))
            .put(Constants.TAGS, row.getString("tags"))
            .put(Constants.FAVORITE, row.getBoolean("favorite"))
            .put(Constants.POST_CONNECT_SCRIPT, row.getString("post_connect_script"))
            .put(Constants.LOGGING_ENABLED, row.getBoolean("logging_enabled"))
            .put(Constants.AGENT_ID, row.getString("agent_id"))
            .put(Constants.CREATED_AT, DbUtil.timestamp(row, "created_at"))
            .put(Constants.UPDATED_AT, DbUtil.timestamp(row, "updated_at"));
    }
}
