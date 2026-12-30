package com.motadata.websession.common;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public final class Constants
{

  private Constants()
  {

  }

  // ---------------- Environment keys ----------------

  public static final String ENV_HTTP_PORT = "HTTP_PORT";

  public static final String ENV_DB_HOST = "DB_HOST";

  public static final String ENV_DB_PORT = "DB_PORT";

  public static final String ENV_DB_NAME = "DB_NAME";

  public static final String ENV_DB_USER = "DB_USER";

  public static final String ENV_DB_PASSWORD = "DB_PASSWORD";

  public static final String ENV_SESSION_TIMEOUT_MINUTES = "SESSION_TIMEOUT_MINUTES";

  public static final String ENV_COOKIE_SECURE = "COOKIE_SECURE";

  public static final String ENV_ENCRYPTION_KEY = "ENCRYPTION_KEY";

  public static final String ENV_ENGINE_MAX_SESSIONS_PER_PROC = "ENGINE_MAX_SESSIONS_PER_PROC";

  public static final String ENV_IDLE_TIMER = "IDLE_TIMER";

  public static final String ENV_ENGINE_BINARY_PATH = "ENGINE_BINARY_PATH";

  public static final String ENV_REFRESH_TOKEN_TTL_DAYS =
    "REFRESH_TOKEN_TTL_DAYS";


  //Refresh Token

  public static final String REFRESH_COOKIE_NAME =
    "WEBSESSION_REFRESH";

  public static final String REFRESH_TOKEN =
    "refresh.token";

  public static final int REFRESH_TOKEN_BYTES = 32;

  // ---------------- Defaults ----------------

  public static final int DEFAULT_HTTP_PORT = 8889;

  public static final String DEFAULT_DB_HOST = "localhost";

  public static final int DEFAULT_DB_PORT = 5432;

  public static final String DEFAULT_DB_NAME = "websession_db";

  public static final String DEFAULT_DB_USER = "websession_app";

  public static final int DEFAULT_SESSION_TIMEOUT_MINUTES = 15;

  public static final int DEFAULT_ENGINE_MAX_SESSIONS_PER_PROC = 5;

  public static final boolean IS_WINDOWS =
    System.getProperty("os.name")
      .toLowerCase(Locale.ROOT)
      .startsWith("windows");

  public static final String DEFAULT_ENGINE_BINARY_PATH =
    "../session-engine/bin/session-engine"
      + (IS_WINDOWS ? ".exe" : "");

  public static final int DEFAULT_SSH_PORT = 22;

  public static final int MIN_PASSWORD_LENGTH = 8;

  public static final int DEFAULT_REFRESH_TOKEN_TTL_DAYS = 7;

  // ---------------- HTTP ----------------

  public static final String CONTENT_TYPE_JSON = "application/json";

  public static final String AUTH_COOKIE_NAME = "WEBSESSION_ID";

  // ---------------- Routing context keys ----------------

  public static final String CTX_USER = "user";

  public static final String CTX_USER_ID = "user.id";

  // ---------------- JWT ----------------

  public static final String JWT_ALGORITHM = "HS256";

  public static final String CLAIM_SUBJECT = "sub";

  // ---------------- Common JSON keys ----------------

  public static final String ID = "id";

  public static final String USER = "user";

  public static final String USERNAME = "username";

  public static final String PASSWORD = "password";

  public static final String PASSWORD_HASH = "password.hash";

  public static final String NAME = "name";

  public static final String MESSAGE = "message";

  public static final String ACCESS_TOKEN = "access.token";

  public static final String CREATED_AT = "created.at";

  public static final String UPDATED_AT = "updated.at";

  public static final String EXPIRES_AT = "expires.at";

  // ---------------- Credential JSON keys ----------------

  public static final String SECRET = "secret";

  public static final String ENCRYPTED_SECRET = "encrypted.secret";

  public static final String AUTH_TYPE = "auth.type";

  public static final String AUTH_TYPE_PASSWORD = "password";

  public static final String AUTH_TYPE_KEY = "key";

  public static final Set<String> AUTH_TYPES = Set.of(AUTH_TYPE_PASSWORD, AUTH_TYPE_KEY);

  // ---------------- Host JSON keys ----------------

  public static final String ADDRESS = "address";

  public static final String PORT = "port";

  public static final String CREDENTIAL = "credential";

  public static final String CREDENTIAL_ID = "credential.id";

  public static final String HOST_ID = "host.id";

  public static final String TAGS = "tags";

  public static final String FAVORITE = "favorite";


  //Regex for IP checking
  private static final String IPV4_REGEX =
    "^(?:(?:25[0-5]|2[0-4][0-9]|1[0-9][0-9]|[1-9]?[0-9])\\.){3}" +
      "(?:25[0-5]|2[0-4][0-9]|1[0-9][0-9]|[1-9]?[0-9])$";

  public static final Pattern IPV4_PATTERN = Pattern.compile(IPV4_REGEX);

}
