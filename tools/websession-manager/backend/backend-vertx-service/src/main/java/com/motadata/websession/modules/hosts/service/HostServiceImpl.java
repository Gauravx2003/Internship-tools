package com.motadata.websession.modules.hosts.service;

import com.motadata.websession.common.Constants;
import com.motadata.websession.common.error.ApiException;
import com.motadata.websession.common.error.ErrorCodes;
import com.motadata.websession.common.util.JsonUtil;
import com.motadata.websession.common.validator.PayloadValidator;
import com.motadata.websession.modules.credentials.service.CredentialService;
import com.motadata.websession.modules.hosts.repository.HostRepository;
import io.vertx.core.Future;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

import java.util.Optional;

public class HostServiceImpl implements HostService
{

    private static final String PORT_MESSAGE = "Port must be between 1 and 65535";

    private static final String CREDENTIAL_ID_MESSAGE = "Invalid credential ID";

    private final HostRepository hostRepository;

    private final CredentialService credentialService;

    public HostServiceImpl(HostRepository hostRepository, CredentialService credentialService)
    {
        this.hostRepository = hostRepository;

        this.credentialService = credentialService;
    }

    /**
     * The host can be linked to a credential in two ways:
     * "credential.id" of an existing credential, or "username" + "password" to create a new one inline.
     */
    @Override
    public Future<JsonObject> create(Long userId, JsonObject payload)
    {
        return PayloadValidator.of(payload)
            .requireNonEmpty(Constants.NAME, "Host name is required")
            .requireNonEmpty(Constants.ADDRESS, "Address is required")
            .validPortIfPresent(Constants.PORT, PORT_MESSAGE)
            .validIdIfPresent(Constants.CREDENTIAL_ID, CREDENTIAL_ID_MESSAGE)
            .validate()
            .compose(valid -> resolveCredentialId(userId, payload))
            .compose(credentialId -> hostRepository.create(userId, toHostRecord(payload, credentialId)));
    }

    @Override
    public Future<JsonObject> get(Long userId, Long id)
    {
        return hostRepository.findById(userId, id).compose(this::orNotFound);
    }

    @Override
    public Future<JsonArray> list(Long userId)
    {
        return hostRepository.listByUserId(userId);
    }

    @Override
    public Future<JsonObject> update(Long userId, Long id, JsonObject payload)
    {
        return PayloadValidator.of(payload)
            .nonEmptyIfPresent(Constants.NAME, "Host name cannot be empty")
            .nonEmptyIfPresent(Constants.ADDRESS, "Address cannot be empty")
            .validPortIfPresent(Constants.PORT, PORT_MESSAGE)
            .validIdIfPresent(Constants.CREDENTIAL_ID, CREDENTIAL_ID_MESSAGE)
            .validate()
            .compose(valid -> verifyCredential(userId, payload.getLong(Constants.CREDENTIAL_ID)))
            .compose(credentialId -> hostRepository.update(userId, id, toHostRecord(payload, credentialId)))
            .compose(this::orNotFound);
    }

    @Override
    public Future<Void> delete(Long userId, Long id)
    {
        return hostRepository.delete(userId, id)
            .compose(deleted -> deleted ? Future.<Void>succeededFuture() : Future.failedFuture(notFound()));
    }

    private Future<Long> resolveCredentialId(Long userId, JsonObject payload)
    {
        Long credentialId = payload.getLong(Constants.CREDENTIAL_ID);

        if (credentialId != null)
        {
            return verifyCredential(userId, credentialId);
        }

        String username = JsonUtil.trimmed(payload, Constants.USERNAME);

        String password = payload.getString(Constants.PASSWORD);

        if (username == null && password == null)
        {
            return Future.succeededFuture();
        }

        if (username == null || password == null || password.isEmpty())
        {
            return Future.failedFuture(new ApiException(400, ErrorCodes.INVALID_REQUEST, "Both username and password are required for an inline credential"));
        }

        JsonObject credential = new JsonObject()
            .put(Constants.NAME, JsonUtil.trimmed(payload, Constants.NAME) + " Credential")
            .put(Constants.USERNAME, username)
            .put(Constants.AUTH_TYPE, Constants.AUTH_TYPE_PASSWORD)
            .put(Constants.SECRET, password);

        return credentialService.create(userId, credential).map(created -> created.getLong(Constants.ID));
    }

    /**
     * Makes sure the credential exists and belongs to the user. A null id is passed through.
     */
    private Future<Long> verifyCredential(Long userId, Long credentialId)
    {
        if (credentialId == null)
        {
            return Future.succeededFuture();
        }

        return credentialService.get(userId, credentialId).map(credential -> credentialId);
    }

    private JsonObject toHostRecord(JsonObject payload, Long credentialId)
    {
        return new JsonObject()
            .put(Constants.NAME, JsonUtil.trimmed(payload, Constants.NAME))
            .put(Constants.ADDRESS, JsonUtil.trimmed(payload, Constants.ADDRESS))
            .put(Constants.PORT, payload.getInteger(Constants.PORT))
            .put(Constants.CREDENTIAL_ID, credentialId)
            .put(Constants.COLOR, payload.getString(Constants.COLOR))
            .put(Constants.TAGS, payload.getString(Constants.TAGS))
            .put(Constants.FAVORITE, payload.getBoolean(Constants.FAVORITE))
            .put(Constants.POST_CONNECT_SCRIPT, payload.getString(Constants.POST_CONNECT_SCRIPT))
            .put(Constants.LOGGING_ENABLED, payload.getBoolean(Constants.LOGGING_ENABLED))
            .put(Constants.AGENT_ID, payload.getString(Constants.AGENT_ID));
    }

    private Future<JsonObject> orNotFound(Optional<JsonObject> host)
    {
        return host.isPresent() ? Future.succeededFuture(host.get()) : Future.failedFuture(notFound());
    }

    private static ApiException notFound()
    {
        return new ApiException(404, ErrorCodes.HOST_NOT_FOUND, "Host not found");
    }
}
