package com.motadata.websession.websocket;

import com.motadata.websession.common.Constants;
import com.motadata.websession.common.util.JsonUtil;
import com.motadata.websession.modules.credentials.service.CredentialService;
import com.motadata.websession.modules.hosts.service.HostService;
import io.vertx.core.Future;
import io.vertx.core.json.JsonObject;

import java.util.regex.Matcher;



public class ConnectionResolver
{

  private final HostService hostService;

  private final CredentialService credentialService;

  public ConnectionResolver(HostService hostService, CredentialService credentialService)
  {

    this.hostService = hostService;
    this.credentialService = credentialService;
  }

  public Future<JsonObject> validateConnection(JsonObject json)
  {

    String host = json.getString("host");

    String username = json.getString("username");
    String authType = json.getString(
      "authType", Constants.AUTH_TYPE_PASSWORD);

    Integer port = json.getInteger("port");

    if (host == null || username == null || authType == null || port == null)
    {
      return Future.failedFuture("Host, Username and password required");
    }

    if (port < 1 || port > 65534)
    {
      return Future.failedFuture("Invalid port");
    }

    Matcher matcher = Constants.IPV4_PATTERN.matcher(host);
    if(!matcher.matches())
    {
      return Future.failedFuture("Invalid host");
    }


    JsonObject connection = new JsonObject()
      .put("host", host)
      .put("sessionId", json.getString("sessionId"))
      .put("username", username)
      .put("authType", authType)
      .put("port", port)
      .put("cols", json.getInteger("cols", 80))
      .put("rows", json.getInteger("rows", 24));

    if (authType.equals(Constants.AUTH_TYPE_PASSWORD))
    {
      String password = json.getString("password");

      if (password == null)
      {
        return Future.failedFuture("Invalid password");
      }

      connection.put("password", password);
    } else if (authType.equals(Constants.AUTH_TYPE_KEY))
    {
      String key = json.getString("privateKey");

      if (key == null || key.isBlank())
      {
        return Future.failedFuture("Invalid key");
      }

      connection.put("privateKey", key);
    } else
    {
      return Future.failedFuture("Invalid auth type");
    }

    return Future.succeededFuture(connection);

  }

  public Future<JsonObject> resolveCredential(Long userId, JsonObject json)
  {

    Long credentialId = json.getLong(Constants.CREDENTIAL_ID);

    if (credentialId == null)
    {
      return validateConnection(json);
    }

    return credentialService.get(userId, credentialId)
      .compose(credential -> {

        String authType = credential.getString(Constants.AUTH_TYPE);


        json.put("username", credential.getString(Constants.USERNAME));
        json.put("authType", authType);

        return credentialService.decryptSecret(userId, credentialId)
          .compose(password -> {

            if (authType.equals(Constants.AUTH_TYPE_PASSWORD))
            {
              json.put("password", password);

            } else if (authType.equals(Constants.AUTH_TYPE_KEY))
            {
              json.put("privateKey", password);

            } else
            {
              return Future.failedFuture("Unsupported Authentication Type");
            }

            return validateConnection(json);
          });

      });
  }

  public Future<JsonObject> resolveConnection(Long userId, JsonObject json)
  {

    Long hostId = json.getLong(Constants.HOST_ID);

    if (hostId == null)
    {
      return resolveCredential(userId, json);
    }

    return hostService.get(userId, hostId)
      .compose(host -> {
        json.put("host", host.getString(Constants.ADDRESS));

        json.put("port", host.getInteger(Constants.PORT));

        JsonObject credential = host.getJsonObject(Constants.CREDENTIAL);

        if (credential != null)
        {
          json.put(Constants.CREDENTIAL_ID, credential.getLong(Constants.ID));
        }

        return resolveCredential(userId, json);
      });
  }


}
