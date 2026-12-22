package com.motadata.websession.common;

import com.motadata.websession.common.error.ApiException;
import com.motadata.websession.common.util.JsonUtil;
import com.motadata.websession.common.validator.PayloadValidator;
import com.motadata.websession.config.AppConfig;
import com.motadata.websession.modules.auth.repository.PgUserRepository;
import com.motadata.websession.modules.auth.repository.UserRepository;
import com.motadata.websession.modules.auth.service.AuthServiceImpl;
import com.motadata.websession.modules.credentials.repository.PgCredentialRepository;
import com.motadata.websession.modules.credentials.service.CredentialService;
import com.motadata.websession.modules.hosts.repository.HostRepository;
import com.motadata.websession.modules.hosts.repository.PgHostRepository;
import com.motadata.websession.modules.hosts.service.HostServiceImpl;
import com.motadata.websession.modules.keys.service.KeyServiceImpl;
import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.junit5.VertxExtension;
import io.vertx.junit5.VertxTestContext;
import io.vertx.sqlclient.Pool;
import io.vertx.sqlclient.PreparedQuery;
import io.vertx.sqlclient.Row;
import io.vertx.sqlclient.RowIterator;
import io.vertx.sqlclient.RowSet;
import io.vertx.sqlclient.Tuple;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.lang.reflect.Proxy;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@ExtendWith(VertxExtension.class)
public class TestLongPrimaryKeys
{

    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\$(\\d+)");

    @Test
    void testJsonUtilAndPayloadValidatorIdChecks(VertxTestContext testContext)
    {
        JsonObject validInt = new JsonObject().put("id", 42);
        JsonObject validLong = new JsonObject().put("id", 5_000_000_000L);
        JsonObject missing = new JsonObject();
        JsonObject zero = new JsonObject().put("id", 0);
        JsonObject negative = new JsonObject().put("id", -10);
        JsonObject text = new JsonObject().put("id", "42");
        JsonObject decimal = new JsonObject().put("id", 1.5);

        Assertions.assertEquals(42L, JsonUtil.optionalId(validInt, "id"));
        Assertions.assertEquals(5_000_000_000L, JsonUtil.optionalId(validLong, "id"));
        Assertions.assertNull(JsonUtil.optionalId(missing, "id"));
        Assertions.assertThrows(IllegalArgumentException.class, () -> JsonUtil.optionalId(zero, "id"));
        Assertions.assertThrows(IllegalArgumentException.class, () -> JsonUtil.optionalId(negative, "id"));
        Assertions.assertThrows(IllegalArgumentException.class, () -> JsonUtil.optionalId(text, "id"));
        Assertions.assertThrows(IllegalArgumentException.class, () -> JsonUtil.optionalId(decimal, "id"));

        PayloadValidator.of(validLong)
            .validIdIfPresent("id", "Invalid ID")
            .validate()
            .compose(v -> PayloadValidator.of(missing).validIdIfPresent("id", "Invalid ID").validate())
            .compose(v -> PayloadValidator.of(text).validIdIfPresent("id", "Invalid ID").validate()
                .recover(err ->
                {
                    testContext.verify(() ->
                    {
                        Assertions.assertInstanceOf(ApiException.class, err);
                        Assertions.assertEquals(400, ((ApiException) err).getStatusCode());
                    });
                    return Future.succeededFuture();
                }))
            .onComplete(testContext.succeedingThenComplete());
    }

    @Test
    void testAuthServiceUsesLongUserIdInJwt(Vertx vertx, VertxTestContext testContext)
    {
        UserRepository stubRepo = new UserRepository()
        {
            @Override
            public Future<Optional<JsonObject>> findByUsername(String username)
            {
                return Future.succeededFuture(Optional.empty());
            }

            @Override
            public Future<JsonObject> create(String username, String passwordHash)
            {
                return Future.succeededFuture(new JsonObject()
                    .put(Constants.ID, 101L)
                    .put(Constants.USERNAME, username)
                    .put(Constants.PASSWORD_HASH, passwordHash)
                    .put(Constants.CREATED_AT, "2026-12-22T00:00:00Z"));
            }
        };

        AppConfig config = new AppConfig(8889, "localhost", 5432, "db", "user", "pass", 15, false, "test-secret-encryption-master-key!", 1, "bin");
        AuthServiceImpl authService = new AuthServiceImpl(vertx, stubRepo, config);

        // Register returns Long id, and login/authenticate round-trips Long id through JWT subject
        authService.register(new JsonObject().put(Constants.USERNAME, "alice").put(Constants.PASSWORD, "Password@123"))
            .compose(publicUser ->
            {
                testContext.verify(() -> Assertions.assertEquals(101L, publicUser.getLong(Constants.ID)));
                String hash = com.motadata.websession.modules.crypto.PasswordHasher.hash("Password@123");
                AuthServiceImpl loginAuth = new AuthServiceImpl(vertx, new UserRepository()
                {
                    @Override
                    public Future<Optional<JsonObject>> findByUsername(String username)
                    {
                        return Future.succeededFuture(Optional.of(new JsonObject()
                            .put(Constants.ID, 101L)
                            .put(Constants.USERNAME, username)
                            .put(Constants.PASSWORD_HASH, hash)
                            .put(Constants.CREATED_AT, "2026-12-22T00:00:00Z")));
                    }

                    @Override
                    public Future<JsonObject> create(String username, String passwordHash)
                    {
                        return stubRepo.create(username, passwordHash);
                    }
                }, config);
                return loginAuth.login(new JsonObject().put(Constants.USERNAME, "alice").put(Constants.PASSWORD, "Password@123"))
                    .compose(res ->
                    {
                        testContext.verify(() -> Assertions.assertEquals(101L, res.getJsonObject(Constants.USER).getLong(Constants.ID)));
                        return loginAuth.authenticate(res.getString(Constants.ACCESS_TOKEN));
                    });
            })
            .onComplete(testContext.succeeding(authenticated -> testContext.verify(() ->
            {
                Assertions.assertEquals(101L, authenticated.getLong(Constants.ID));
                Assertions.assertEquals("alice", authenticated.getString(Constants.USERNAME));
                testContext.completeNow();
            })));
    }

    @Test
    void testHostAndKeyServicesUseLongIds(Vertx vertx, VertxTestContext testContext)
    {
        AtomicReference<JsonObject> capturedHostRecord = new AtomicReference<>();

        CredentialService stubCredentialService = new CredentialService()
        {
            @Override
            public Future<JsonObject> create(Long userId, JsonObject payload)
            {
                return Future.succeededFuture(new JsonObject()
                    .put(Constants.ID, 77L)
                    .put(Constants.NAME, payload.getString(Constants.NAME))
                    .put(Constants.USERNAME, payload.getString(Constants.USERNAME))
                    .put(Constants.AUTH_TYPE, payload.getString(Constants.AUTH_TYPE)));
            }

            @Override
            public Future<JsonObject> get(Long userId, Long id)
            {
                return Future.succeededFuture(new JsonObject()
                    .put(Constants.ID, id)
                    .put(Constants.USERNAME, "ubuntu"));
            }

            @Override
            public Future<JsonArray> list(Long userId)
            {
                return Future.succeededFuture(new JsonArray());
            }

            @Override
            public Future<JsonObject> update(Long userId, Long id, JsonObject payload)
            {
                return Future.succeededFuture(new JsonObject().put(Constants.ID, id));
            }

            @Override
            public Future<Void> delete(Long userId, Long id)
            {
                return Future.succeededFuture();
            }

            @Override
            public Future<String> decryptSecret(Long userId, Long id)
            {
                return Future.succeededFuture("secret");
            }
        };

        HostRepository stubHostRepository = new HostRepository()
        {
            @Override
            public Future<JsonObject> create(Long userId, JsonObject host)
            {
                capturedHostRecord.set(host);
                return Future.succeededFuture(new JsonObject().put(Constants.ID, 55L).put(Constants.CREDENTIAL, new JsonObject().put(Constants.ID, host.getLong(Constants.CREDENTIAL_ID))));
            }

            @Override
            public Future<Optional<JsonObject>> findById(Long userId, Long id)
            {
                return Future.succeededFuture(Optional.empty());
            }

            @Override
            public Future<JsonArray> listByUserId(Long userId)
            {
                return Future.succeededFuture(new JsonArray());
            }

            @Override
            public Future<Optional<JsonObject>> update(Long userId, Long id, JsonObject host)
            {
                capturedHostRecord.set(host);
                return Future.succeededFuture(Optional.of(new JsonObject().put(Constants.ID, id).put(Constants.CREDENTIAL, new JsonObject().put(Constants.ID, host.getLong(Constants.CREDENTIAL_ID)))));
            }

            @Override
            public Future<Boolean> delete(Long userId, Long id)
            {
                return Future.succeededFuture(true);
            }
        };

        HostServiceImpl hostService = new HostServiceImpl(stubHostRepository, stubCredentialService);
        KeyServiceImpl keyService = new KeyServiceImpl(vertx, stubCredentialService);

        keyService.generateKey(10L, new JsonObject().put(Constants.NAME, "my-key").put(Constants.USERNAME, "root"))
            .compose(generated ->
            {
                testContext.verify(() -> Assertions.assertEquals(77L, generated.getLong(Constants.CREDENTIAL_ID)));
                return hostService.create(10L, new JsonObject()
                    .put(Constants.NAME, "prod-box")
                    .put(Constants.ADDRESS, "10.0.0.1")
                    .put(Constants.USERNAME, "root")
                    .put(Constants.PASSWORD, "pw"));
            })
            .compose(createdHost ->
            {
                testContext.verify(() ->
                {
                    Assertions.assertEquals(55L, createdHost.getLong(Constants.ID));
                    Assertions.assertEquals(77L, capturedHostRecord.get().getLong(Constants.CREDENTIAL_ID));
                });
                return hostService.update(10L, 55L, new JsonObject().put(Constants.CREDENTIAL_ID, 88L));
            })
            .compose(updatedHost ->
            {
                testContext.verify(() ->
                {
                    Assertions.assertEquals(88L, capturedHostRecord.get().getLong(Constants.CREDENTIAL_ID));
                    Assertions.assertEquals(88L, updatedHost.getJsonObject(Constants.CREDENTIAL).getLong(Constants.ID));
                });
                return hostService.update(10L, 55L, new JsonObject().put(Constants.CREDENTIAL_ID, "not-a-long"))
                    .recover(err ->
                    {
                        testContext.verify(() ->
                        {
                            Assertions.assertInstanceOf(ApiException.class, err);
                            Assertions.assertEquals(400, ((ApiException) err).getStatusCode());
                        });
                        return Future.succeededFuture();
                    });
            })
            .onComplete(testContext.succeedingThenComplete());
    }

    @Test
    void testRepositoriesBindExactParameterCountsAndLongIds(VertxTestContext testContext)
    {
        List<String> executedSql = new ArrayList<>();
        List<Tuple> executedTuples = new ArrayList<>();

        Row mockRow = (Row) Proxy.newProxyInstance(
            Row.class.getClassLoader(),
            new Class<?>[]{Row.class},
            (proxy, method, args) ->
            {
                String name = method.getName();
                if ("getLong".equals(name))
                {
                    return "credential_id".equals(args[0]) ? 88L : 123L;
                }
                if ("getInteger".equals(name))
                {
                    return 22;
                }
                if ("getBoolean".equals(name))
                {
                    return false;
                }
                if ("getOffsetDateTime".equals(name))
                {
                    return OffsetDateTime.now();
                }
                if ("getString".equals(name))
                {
                    return "val";
                }
                return null;
            }
        );

        RowSet<Row> mockRowSet = createMockRowSet(mockRow);
        Pool mockPool = createMockPool(executedSql, executedTuples, mockRowSet);

        PgUserRepository userRepo = new PgUserRepository(mockPool);
        PgCredentialRepository credRepo = new PgCredentialRepository(mockPool);
        PgHostRepository hostRepo = new PgHostRepository(mockPool);

        userRepo.create("bob", "hash")
            .compose(user ->
            {
                testContext.verify(() -> Assertions.assertEquals(123L, user.getLong(Constants.ID)));
                return credRepo.create(123L, new JsonObject()
                    .put(Constants.NAME, "cred")
                    .put(Constants.USERNAME, "root")
                    .put(Constants.AUTH_TYPE, Constants.AUTH_TYPE_PASSWORD)
                    .put(Constants.ENCRYPTED_SECRET, "enc"));
            })
            .compose(cred ->
            {
                testContext.verify(() -> Assertions.assertEquals(123L, cred.getLong(Constants.ID)));
                return hostRepo.create(123L, new JsonObject()
                    .put(Constants.NAME, "host")
                    .put(Constants.ADDRESS, "127.0.0.1")
                    .put(Constants.CREDENTIAL_ID, 88L));
            })
            .compose(host ->
            {
                testContext.verify(() ->
                {
                    Assertions.assertEquals(123L, host.getLong(Constants.ID));
                    Assertions.assertEquals(88L, host.getJsonObject(Constants.CREDENTIAL).getLong(Constants.ID));
                });
                return hostRepo.update(123L, 55L, new JsonObject().put(Constants.CREDENTIAL_ID, 88L));
            })
            .onComplete(testContext.succeeding(updated -> testContext.verify(() ->
            {
                Assertions.assertTrue(updated.isPresent());
                Assertions.assertEquals(4, executedSql.size());

                for (int i = 0; i < executedSql.size(); i++)
                {
                    String sql = executedSql.get(i);
                    Tuple tuple = executedTuples.get(i);
                    Assertions.assertEquals(maxPlaceholder(sql), tuple.size(), "Placeholder count mismatch for SQL: " + sql);
                }

                // Verify userId / id / credentialId bound as Long in host update
                Tuple hostUpdateTuple = executedTuples.get(3);
                Assertions.assertEquals(123L, hostUpdateTuple.getLong(0));
                Assertions.assertEquals(55L, hostUpdateTuple.getLong(1));
                Assertions.assertEquals(88L, hostUpdateTuple.getLong(5));

                testContext.completeNow();
            })));
    }

    private static int maxPlaceholder(String sql)
    {
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(sql);
        int max = 0;
        while (matcher.find())
        {
            max = Math.max(max, Integer.parseInt(matcher.group(1)));
        }
        return max;
    }

    @SuppressWarnings("unchecked")
    private static RowSet<Row> createMockRowSet(Row row)
    {
        return (RowSet<Row>) Proxy.newProxyInstance(
            RowSet.class.getClassLoader(),
            new Class<?>[]{RowSet.class},
            (proxy, method, args) ->
            {
                if ("iterator".equals(method.getName()))
                {
                    return Proxy.newProxyInstance(
                        RowIterator.class.getClassLoader(),
                        new Class<?>[]{RowIterator.class},
                        new java.lang.reflect.InvocationHandler()
                        {
                            private boolean used = false;

                            @Override
                            public Object invoke(Object itProxy, java.lang.reflect.Method itMethod, Object[] itArgs)
                            {
                                if ("hasNext".equals(itMethod.getName()))
                                {
                                    return !used;
                                }
                                if ("next".equals(itMethod.getName()))
                                {
                                    used = true;
                                    return row;
                                }
                                return null;
                            }
                        }
                    );
                }
                if ("size".equals(method.getName()) || "rowCount".equals(method.getName()))
                {
                    return 1;
                }
                return null;
            }
        );
    }

    @SuppressWarnings("unchecked")
    private static Pool createMockPool(List<String> executedSql, List<Tuple> executedTuples, RowSet<Row> rowSet)
    {
        return (Pool) Proxy.newProxyInstance(
            Pool.class.getClassLoader(),
            new Class<?>[]{Pool.class},
            (poolProxy, poolMethod, poolArgs) ->
            {
                if ("preparedQuery".equals(poolMethod.getName()))
                {
                    String sql = (String) poolArgs[0];
                    return Proxy.newProxyInstance(
                        PreparedQuery.class.getClassLoader(),
                        new Class<?>[]{PreparedQuery.class},
                        (pqProxy, pqMethod, pqArgs) ->
                        {
                            if ("execute".equals(pqMethod.getName()))
                            {
                                executedSql.add(sql);
                                executedTuples.add((Tuple) pqArgs[0]);
                                return Future.succeededFuture(rowSet);
                            }
                            return null;
                        }
                    );
                }
                return null;
            }
        );
    }
}
