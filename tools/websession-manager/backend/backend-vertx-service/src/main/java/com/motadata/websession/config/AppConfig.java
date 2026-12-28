package com.motadata.websession.config;

import com.motadata.websession.common.Constants;
import io.github.cdimascio.dotenv.Dotenv;

import java.nio.file.Path;

public class AppConfig
{

  private final int httpPort;

  private final String dbHost;

  private final int dbPort;

  private final String dbName;

  private final String dbUser;

  private final String dbPassword;

  private final int accessTokenTtlMinutes;

  private final int refreshTokenTtlDays;

  private final boolean cookieSecure;

  private final String encryptionKey;

  private final int engineMaxSessionsPerProcess;

  private final int idleTimer;

  private final String engineBinaryPath;

  public AppConfig(
    int httpPort,
    String dbHost,
    int dbPort,
    String dbName,
    String dbUser,
    String dbPassword,
    int accessTokenTtlMinutes,
    boolean cookieSecure,
    int refreshTokenTtlDays,
    String encryptionKey,
    int engineMaxSessionsPerProcess,
    int idleTimer,
    String engineBinaryPath)
  {

    this.httpPort = httpPort;

    this.dbHost = dbHost;

    this.dbPort = dbPort;

    this.dbName = dbName;

    this.dbUser = dbUser;

    this.dbPassword = dbPassword;

    this.accessTokenTtlMinutes = accessTokenTtlMinutes;

    this.cookieSecure = cookieSecure;

    this.refreshTokenTtlDays = refreshTokenTtlDays;

    this.encryptionKey = encryptionKey;

    this.engineMaxSessionsPerProcess = engineMaxSessionsPerProcess;

    this.idleTimer = idleTimer;

    this.engineBinaryPath = engineBinaryPath;
  }

  public static AppConfig load()
  {

    Dotenv dotenv = Dotenv.configure().ignoreIfMissing().load();

    String encryptionKey = dotenv.get(Constants.ENV_ENCRYPTION_KEY);

    if (encryptionKey == null || encryptionKey.isBlank())
    {
      throw new IllegalStateException(Constants.ENV_ENCRYPTION_KEY + " must be set");
    }

    String engineBinaryPath = Path.of(dotenv.get(Constants.ENV_ENGINE_BINARY_PATH, Constants.DEFAULT_ENGINE_BINARY_PATH))
      .toAbsolutePath()
      .normalize()
      .toString();

    return new AppConfig(
      getInt(dotenv, Constants.ENV_HTTP_PORT, Constants.DEFAULT_HTTP_PORT),
      dotenv.get(Constants.ENV_DB_HOST, Constants.DEFAULT_DB_HOST),
      getInt(dotenv, Constants.ENV_DB_PORT, Constants.DEFAULT_DB_PORT),
      dotenv.get(Constants.ENV_DB_NAME, Constants.DEFAULT_DB_NAME),
      dotenv.get(Constants.ENV_DB_USER, Constants.DEFAULT_DB_USER),
      dotenv.get(Constants.ENV_DB_PASSWORD, ""),
      getInt(dotenv, Constants.ENV_SESSION_TIMEOUT_MINUTES, Constants.DEFAULT_SESSION_TIMEOUT_MINUTES),
      Boolean.parseBoolean(dotenv.get(Constants.ENV_COOKIE_SECURE, "false")),
      getInt(dotenv, Constants.ENV_REFRESH_TOKEN_TTL_DAYS, Constants.DEFAULT_REFRESH_TOKEN_TTL_DAYS),
      encryptionKey,
      getInt(dotenv, Constants.ENV_ENGINE_MAX_SESSIONS_PER_PROC, Constants.DEFAULT_ENGINE_MAX_SESSIONS_PER_PROC),
      getInt(dotenv, Constants.ENV_IDLE_TIMER, 5 ),
      engineBinaryPath
    );
  }

  private static int getInt(Dotenv dotenv, String key, int defaultValue)
  {

    String value = dotenv.get(key);

    return value == null || value.isBlank() ? defaultValue : Integer.parseInt(value.trim());
  }

  public int getHttpPort()
  {

    return httpPort;
  }

  public String getDbHost()
  {

    return dbHost;
  }

  public int getDbPort()
  {

    return dbPort;
  }

  public String getDbName()
  {

    return dbName;
  }

  public String getDbUser()
  {

    return dbUser;
  }

  public String getDbPassword()
  {

    return dbPassword;
  }

  public int getAccessTokenTtlMinutes()
  {

    return accessTokenTtlMinutes;
  }

  public boolean isCookieSecure()
  {

    return cookieSecure;
  }

  public int getRefreshTokenTtlDays()
  {

    return refreshTokenTtlDays;
  }

  public String getEncryptionKey()
  {

    return encryptionKey;
  }

  public int getEngineMaxSessionsPerProcess()
  {

    return engineMaxSessionsPerProcess;
  }

  public String getEngineBinaryPath()
  {

    return engineBinaryPath;
  }

  public int getIdleTimer(){
    return idleTimer;
  }
}
