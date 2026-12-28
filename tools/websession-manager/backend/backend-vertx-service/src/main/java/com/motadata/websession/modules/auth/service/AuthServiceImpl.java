package com.motadata.websession.modules.auth.service;

import com.motadata.websession.common.Constants;
import com.motadata.websession.common.error.ApiException;
import com.motadata.websession.common.error.ErrorCodes;
import com.motadata.websession.common.util.TokenUtil;
import com.motadata.websession.common.validator.PayloadValidator;
import com.motadata.websession.config.AppConfig;
import com.motadata.websession.modules.auth.repository.RefreshTokenRepository;
import com.motadata.websession.modules.auth.repository.UserRepository;
import com.motadata.websession.modules.crypto.PasswordHasher;
import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.auth.JWTOptions;
import io.vertx.ext.auth.PubSecKeyOptions;
import io.vertx.ext.auth.authentication.TokenCredentials;
import io.vertx.ext.auth.jwt.JWTAuth;
import io.vertx.ext.auth.jwt.JWTAuthOptions;

import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.Set;

public class AuthServiceImpl implements AuthService
{

  private final Vertx vertx;

  private final UserRepository userRepository;

  private final JWTAuth jwtAuth;

  private final JWTOptions jwtOptions;

  private final RefreshTokenRepository refreshTokenRepository;

  private final int refreshTokenTtlDays;

  public AuthServiceImpl(Vertx vertx, UserRepository userRepository, RefreshTokenRepository refreshTokenRepository, AppConfig config)
  {

    this.vertx = vertx;

    this.userRepository = userRepository;

    this.refreshTokenRepository = refreshTokenRepository;

    this.refreshTokenTtlDays = config.getRefreshTokenTtlDays();

    PubSecKeyOptions signingKey = new PubSecKeyOptions()
      .setAlgorithm(Constants.JWT_ALGORITHM)
      .setBuffer(config.getEncryptionKey());

    this.jwtAuth = JWTAuth.create(vertx, new JWTAuthOptions().addPubSecKey(signingKey));

    this.jwtOptions = new JWTOptions()
      .setAlgorithm(Constants.JWT_ALGORITHM)
      .setExpiresInMinutes(config.getAccessTokenTtlMinutes());
  }

  @Override
  public Future<JsonObject> register(JsonObject payload)
  {

    return PayloadValidator.of(payload)
      .requireNonEmpty(Constants.USERNAME, "Username is required")
      .requireMaxLength(Constants.USERNAME, 64, "Username must be upto 64 character Long")
      .requireMinLength(Constants.PASSWORD, Constants.MIN_PASSWORD_LENGTH, "Password must be at least " + Constants.MIN_PASSWORD_LENGTH + " characters")
      .validate()
      .compose(valid -> vertx.executeBlocking(() -> PasswordHasher.hash(payload.getString(Constants.PASSWORD)), false))
      .compose(passwordHash -> userRepository.create(payload.getString(Constants.USERNAME).trim(), passwordHash))
      .map(this::toPublicUser);
  }

  @Override
  public Future<JsonObject> login(JsonObject payload)
  {

    return PayloadValidator.of(payload)
      .requireNonEmpty(Constants.USERNAME, "Username is required")
      .requireNonEmpty(Constants.PASSWORD, "Password is required")
      .validate()
      .compose(valid -> userRepository.findByUsername(payload.getString(Constants.USERNAME).trim()))
      .compose(existingUser ->
      {
        if (existingUser.isEmpty())
        {
          return Future.failedFuture(invalidCredentials());
        }

        return verifyPassword(payload.getString(Constants.PASSWORD), existingUser.get());
      })
      .compose(this::issueTokens);
  }

  @Override
  public Future<Void> logout(String refreshToken)
  {

    if (refreshToken == null || refreshToken.isBlank())
    {
      return Future.succeededFuture();
    }

    return refreshTokenRepository.revoke(
      TokenUtil.hashToken(refreshToken)
    );
  }

  @Override
  public Future<JsonObject> refresh(String refreshToken)
  {

    if (refreshToken == null || refreshToken.isEmpty())
    {
      return Future.failedFuture(invalidRefrehToken());
    }

    String oldTokenHash = TokenUtil.hashToken(refreshToken);

    String newRefreshToken = TokenUtil.generateRefreshToken();

    String newRefreshTokenHash = TokenUtil.hashToken(newRefreshToken);

    return refreshTokenRepository.rotate(oldTokenHash, newRefreshTokenHash)
      .compose(result -> {
        if (result.isEmpty())
        {
          return Future.failedFuture(invalidRefrehToken());
        }

        JsonObject user = result.get();

        return Future.succeededFuture(
          new JsonObject()
            .put(Constants.USER, toPublicUser(user))
            .put(Constants.ACCESS_TOKEN, generateAccessToken(user))
            .put(Constants.REFRESH_TOKEN, newRefreshToken)
            .put(Constants.EXPIRES_AT, user.getString(Constants.EXPIRES_AT))
        );
      });
  }

  private Future<JsonObject> issueTokens(JsonObject user)
  {

    String accessToken = generateAccessToken(user);

    String refreshToken = TokenUtil.generateRefreshToken();

    String tokenHash = TokenUtil.hashToken(refreshToken);

    OffsetDateTime expiresAt = OffsetDateTime.now().plusDays(refreshTokenTtlDays);

    return refreshTokenRepository.create(user.getLong(Constants.ID), tokenHash, expiresAt)
      .map(v -> new JsonObject()
        .put(Constants.USER, toPublicUser(user))
        .put(Constants.ACCESS_TOKEN, accessToken)
        .put(Constants.REFRESH_TOKEN, refreshToken)
        .put(Constants.EXPIRES_AT, expiresAt.toString()));
  }

  @Override
  public Future<JsonObject> authenticate(String accessToken)
  {

    if (accessToken == null || accessToken.isBlank())
    {
      return Future.failedFuture(
        new ApiException(
          401,
          ErrorCodes.UNAUTHORIZED,
          "Authentication required"
        )
      );
    }


    return jwtAuth.authenticate(
        new TokenCredentials(accessToken))
      .map(user ->
      {
        Long userId = Long.valueOf(
          user.principal()
            .getString(Constants.CLAIM_SUBJECT)
        );

        if (userId <= 0)
        {
          throw new IllegalArgumentException("Invalid user ID");
        }

        return new JsonObject()
          .put(Constants.ID, userId)
          .put(
            Constants.USERNAME,
            user.principal().getString(Constants.USERNAME)
          );
      })
      .recover(error ->
        Future.failedFuture(
          new ApiException(
            401,
            ErrorCodes.UNAUTHORIZED,
            "Session expired or invalid"
          )
        )
      );
  }

  private Future<JsonObject> verifyPassword(String password, JsonObject user)
  {

    return vertx.executeBlocking(() -> PasswordHasher.verify(password, user.getString(Constants.PASSWORD_HASH)), false)
      .compose(matches -> matches ? Future.succeededFuture(user) : Future.failedFuture(invalidCredentials()));
  }

  private String generateAccessToken(JsonObject user)
  {

    JsonObject claims = new JsonObject()
      .put(Constants.CLAIM_SUBJECT, user.getLong(Constants.ID).toString())
      .put(Constants.USERNAME, user.getString(Constants.USERNAME));

    return jwtAuth.generateToken(claims, jwtOptions);
  }

  private JsonObject toPublicUser(JsonObject user)
  {

    return new JsonObject()
      //.put(Constants.ID, user.getLong(Constants.ID))
      .put(Constants.USERNAME, user.getString(Constants.USERNAME))
      .put(Constants.CREATED_AT, user.getString(Constants.CREATED_AT));
  }

  private static ApiException invalidCredentials()
  {

    return new ApiException(401, ErrorCodes.INVALID_CREDENTIALS, "Invalid username or password");
  }

  private static ApiException invalidRefrehToken()
  {

    return new ApiException(401, ErrorCodes.UNAUTHORIZED, "Refresh Token Expired");
  }
}
