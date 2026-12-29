package com.motadata.websession.websocket;

import com.motadata.websession.eventbus.EventBusAddresses;
import com.motadata.websession.modules.hosts.repository.PgHostKeyRepository;
import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.http.ServerWebSocket;
import io.vertx.core.json.Json;
import io.vertx.core.json.JsonObject;

import java.net.http.WebSocket;
import java.util.HashMap;
import java.util.Map;

public class HostKeyVerifier
{

  private final PgHostKeyRepository hostKeyRepository;

  private final Vertx vertx;

  private final Map<String, JsonObject> pendingHostKeys = new HashMap<>();

  public HostKeyVerifier(Vertx vertx, PgHostKeyRepository hostKeyRepository)
  {

    this.hostKeyRepository = hostKeyRepository;
    this.vertx = vertx;
  }

  public void sendHostKeyReply(String sessionId, boolean accepted)
  {

    vertx.eventBus().send(EventBusAddresses.ENGINE_HOST_KEY_REPLY, new JsonObject().put("sessionId", sessionId).put("accepted", accepted));
  }

  public boolean matchHostKey(JsonObject received, JsonObject stored)
  {

    return received.getString("algorithm").equals(stored.getString("algorithm")) && received.getString("fingerprint").equals(stored.getString("fingerprint"));
  }


  public void verifyHostKey(Long userId, String sessionId, JsonObject frame, ServerWebSocket ws)
  {

    String host = frame.getString("host");
    int port = frame.getInteger("port");


    hostKeyRepository.find(userId, host, port).onSuccess(stored -> {

      if (ws.isClosed())
      {
        return;
      }

      if (stored.isEmpty())
      {
        pendingHostKeys.put(sessionId, frame.copy());
        ws.writeTextMessage(frame.encode());
        return;
      }


      boolean matches = matchHostKey(frame, stored.get());

      if (!matches)
      {
        ws.writeTextMessage(new JsonObject().put("type", "error").put("sessionId", sessionId).put("message", "WARNING: HOST FINGERPRINT CHANGED").encode());
      }

      sendHostKeyReply(sessionId, matches);
    }).onFailure(err -> {
      sendHostKeyReply(sessionId, false);
    });

  }

  public void handleHostKeyReply(Long userId, String sessionId, JsonObject frame, ServerWebSocket ws)
  {

    JsonObject pending = pendingHostKeys.remove(sessionId);

    if (pending == null)
    {
      return;
    }

    if (!frame.getBoolean("accepted"))
    {
      sendHostKeyReply(sessionId, false);
      return;
    }

    String host = pending.getString("host");
    int port = pending.getInteger("port");
    String fingerprint = pending.getString("fingerprint");
    String algorithm = pending.getString("algorithm");

    hostKeyRepository.trust(userId, host, port, algorithm, fingerprint).compose(inserted -> {

      if (inserted)
      {
        return Future.succeededFuture(true);
      }

      return hostKeyRepository.find(userId, host, port).map(stored -> stored.isPresent() && matchHostKey(pending, stored.get()));

    }).onSuccess(accepted -> {
      if (!ws.isClosed())
      {
        sendHostKeyReply(sessionId, accepted);
      }
    }).onFailure(err -> {
      sendHostKeyReply(sessionId, false);
    });


  }

  public void removePending(String sessionId)
  {

    pendingHostKeys.remove(sessionId);
  }

  public void clear()
  {

    pendingHostKeys.clear();
  }

}
