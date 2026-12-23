package com.motadata.websession.common.util;

import com.motadata.websession.common.Constants;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

public final class TokenUtil
{
  private static final SecureRandom RANDOM =
    new SecureRandom();

  private TokenUtil()
  {
  }

  public static String generateRefreshToken()
  {
    byte[] bytes =
      new byte[Constants.REFRESH_TOKEN_BYTES];

    RANDOM.nextBytes(bytes);

    return Base64.getUrlEncoder()
      .withoutPadding()
      .encodeToString(bytes);
  }

  public static String hashToken(String token)
  {
    try
    {
      MessageDigest digest =
        MessageDigest.getInstance("SHA-256");

      byte[] hash = digest.digest(
        token.getBytes(StandardCharsets.UTF_8)
      );

      return HexFormat.of().formatHex(hash);
    }
    catch (NoSuchAlgorithmException e)
    {
      throw new IllegalStateException(
        "SHA-256 unavailable", e
      );
    }
  }
}
