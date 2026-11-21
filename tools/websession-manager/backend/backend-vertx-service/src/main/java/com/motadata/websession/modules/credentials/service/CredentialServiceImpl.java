package com.motadata.websession.modules.credentials.service;

import com.motadata.websession.common.Constants;
import com.motadata.websession.common.error.ApiException;
import com.motadata.websession.common.error.ErrorCodes;
import com.motadata.websession.common.util.JsonUtil;
import com.motadata.websession.common.validator.PayloadValidator;
import com.motadata.websession.config.AppConfig;
import com.motadata.websession.modules.credentials.repository.CredentialRepository;
import com.motadata.websession.modules.crypto.AesGcmEncryption;
import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

import java.util.Optional;

public class CredentialServiceImpl implements CredentialService
{

    private static final String AUTH_TYPE_MESSAGE = "Auth type must be one of " + Constants.AUTH_TYPES;

    private final Vertx vertx;

    private final CredentialRepository credentialRepository;

    private final String encryptionKey;

    public CredentialServiceImpl(Vertx vertx, CredentialRepository credentialRepository, AppConfig config)
    {
        this.vertx = vertx;

        this.credentialRepository = credentialRepository;

        this.encryptionKey = config.getEncryptionKey();
    }

    @Override
    public Future<JsonObject> create(String userId, JsonObject payload)
    {
        return PayloadValidator.of(payload)
            .requireNonEmpty(Constants.NAME, "Credential name is required")
            .requireNonEmpty(Constants.USERNAME, "Username is required")
            .requireNonEmpty(Constants.SECRET, "Secret is required")
            .oneOfIfPresent(Constants.AUTH_TYPE, Constants.AUTH_TYPES, AUTH_TYPE_MESSAGE)
            .validate()
            .compose(valid -> encrypt(payload.getString(Constants.SECRET)))
            .compose(encryptedSecret -> credentialRepository.create(userId, new JsonObject()
                .put(Constants.NAME, JsonUtil.trimmed(payload, Constants.NAME))
                .put(Constants.USERNAME, JsonUtil.trimmed(payload, Constants.USERNAME))
                .put(Constants.AUTH_TYPE, payload.getString(Constants.AUTH_TYPE, Constants.AUTH_TYPE_PASSWORD))
                .put(Constants.ENCRYPTED_SECRET, encryptedSecret)));
    }

    @Override
    public Future<JsonObject> get(String userId, String id)
    {
        return credentialRepository.findById(userId, id).compose(this::orNotFound);
    }

    @Override
    public Future<JsonArray> list(String userId)
    {
        return credentialRepository.listByUserId(userId);
    }

    @Override
    public Future<JsonObject> update(String userId, String id, JsonObject payload)
    {
        return PayloadValidator.of(payload)
            .nonEmptyIfPresent(Constants.NAME, "Credential name cannot be empty")
            .nonEmptyIfPresent(Constants.USERNAME, "Username cannot be empty")
            .nonEmptyIfPresent(Constants.SECRET, "Secret cannot be empty")
            .oneOfIfPresent(Constants.AUTH_TYPE, Constants.AUTH_TYPES, AUTH_TYPE_MESSAGE)
            .validate()
            .compose(valid -> payload.containsKey(Constants.SECRET) ? encrypt(payload.getString(Constants.SECRET)) : Future.<String>succeededFuture())
            .compose(encryptedSecret -> credentialRepository.update(userId, id, new JsonObject()
                .put(Constants.NAME, JsonUtil.trimmed(payload, Constants.NAME))
                .put(Constants.USERNAME, JsonUtil.trimmed(payload, Constants.USERNAME))
                .put(Constants.AUTH_TYPE, payload.getString(Constants.AUTH_TYPE))
                .put(Constants.ENCRYPTED_SECRET, encryptedSecret)))
            .compose(this::orNotFound);
    }

    @Override
    public Future<Void> delete(String userId, String id)
    {
        return credentialRepository.delete(userId, id)
            .compose(deleted -> deleted ? Future.<Void>succeededFuture() : Future.failedFuture(notFound()));
    }

    @Override
    public Future<String> decryptSecret(String userId, String id)
    {
        return credentialRepository.findEncryptedSecret(userId, id)
            .compose(secret -> secret.isPresent() ? Future.succeededFuture(secret.get()) : Future.failedFuture(notFound()))
            .compose(encryptedSecret -> vertx.executeBlocking(() -> AesGcmEncryption.decrypt(encryptedSecret, encryptionKey), false));
    }

    private Future<String> encrypt(String secret)
    {
        return vertx.executeBlocking(() -> AesGcmEncryption.encrypt(secret, encryptionKey), false);
    }

    private Future<JsonObject> orNotFound(Optional<JsonObject> credential)
    {
        return credential.isPresent() ? Future.succeededFuture(credential.get()) : Future.failedFuture(notFound());
    }

    private static ApiException notFound()
    {
        return new ApiException(404, ErrorCodes.CREDENTIAL_NOT_FOUND, "Credential not found");
    }
}
