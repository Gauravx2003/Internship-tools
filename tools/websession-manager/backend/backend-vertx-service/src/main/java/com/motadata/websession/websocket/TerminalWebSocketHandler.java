package com.motadata.websession.websocket;

import com.motadata.websession.eventbus.EventBusAddresses;
import com.motadata.websession.modules.hosts.service.HostService;
import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.eventbus.MessageConsumer;
import io.vertx.core.http.ServerWebSocket;
import io.vertx.core.json.JsonObject;

import java.util.HashMap;
import java.util.Map;

public class TerminalWebSocketHandler
{

  private final Vertx vertx;

  private final ConnectionResolver connectionResolver;

  private final HostKeyVerifier hostKeyVerifier;

  // sessionId -> consumer of that session's engine output. Only touched on this event loop.
  private final Map<String, MessageConsumer<JsonObject>> outputConsumers = new HashMap<>();

  public TerminalWebSocketHandler(Vertx vertx, ConnectionResolver connectionResolver, HostKeyVerifier hostKeyVerifier)
  {

    this.vertx = vertx;
    this.connectionResolver = connectionResolver;
    this.hostKeyVerifier = hostKeyVerifier;
  }


  public void handleTerminalWebSocket(Long userId, String sessionId, ServerWebSocket ws)
  {
    // A second socket for the same session would overwrite (and leak) the first consumer.
    // No close handler is set on purpose, so this rejected socket cannot close the real session.
    if (outputConsumers.containsKey(sessionId))
    {
      ws.close((short) 1008, "session already connected");

      return;
    }


    System.out.println("[WS] Client connected for session: " + sessionId);

    // Engine -> browser
    MessageConsumer<JsonObject> consumer = vertx.eventBus()
      .consumer(EventBusAddresses.clientSessionOut(sessionId), message ->
      {
        JsonObject frame = message.body();

        String type = frame.getString("type");

        if ("host_key".equals(type))
        {
          hostKeyVerifier.verifyHostKey(userId, sessionId, frame, ws);
          return;
        }

        if ("closed".equals(type))
        {
          hostKeyVerifier.removePending(sessionId);

          ws.writeTextMessage(frame.encode())
            .onComplete(result ->
              ws.close((short) 1000, "SSH session closed"));

          return;
        }

        ws.writeTextMessage(frame.encode());
      });


    outputConsumers.put(sessionId, consumer);

    // Browser -> engine. The sessionId comes from the connection, never from the browser's JSON.
    ws.textMessageHandler(text ->
    {

      System.out.println("[WS] got message, length=" + text.length());

      try
      {
        JsonObject json = new JsonObject(text);

        json.put("sessionId", sessionId);

        switch (json.getString("type", ""))
        {

          case "open" ->
          {

            Future.succeededFuture(json)
              .compose(request -> connectionResolver.resolveConnection(userId, request)
                .compose(connection -> vertx.eventBus().request(EventBusAddresses.ENGINE_OPEN, connection))
                .onFailure(err -> {

                  ws.writeTextMessage(new JsonObject()
                    .put("type", "error")
                    .put("sessionId", sessionId)
                    .put("message", err.getMessage())
                    .encode());

                })
              );

          }

          case "input" -> vertx.eventBus().send(EventBusAddresses.ENGINE_INPUT, json);

          case "resize" -> vertx.eventBus().send(EventBusAddresses.ENGINE_RESIZE, json);

          case "host_key_reply" -> hostKeyVerifier.handleHostKeyReply(userId, sessionId, json, ws);

          default ->
          {
          }
        }
      } catch (Exception e)
      {
        System.err.println("[WS] Invalid JSON from client for session " + sessionId + ": " + e.getMessage());

        ws.writeTextMessage(new JsonObject().put("type", "error").put("sessionId", sessionId)
          .put("message", "invalid message").encode());
      }
    });

    ws.exceptionHandler(err -> System.err.println("[WS] exception: " + err));

    ws.closeHandler(v ->
    {
      System.out.println("[WS] closed code=" + ws.closeStatusCode() + " reason=" + ws.closeReason());

      MessageConsumer<JsonObject> removed = outputConsumers.remove(sessionId);

      hostKeyVerifier.removePending(sessionId);

      if (removed != null)
      {
        removed.unregister();
      }

      vertx.eventBus().send(EventBusAddresses.ENGINE_CLOSE, new JsonObject().put("sessionId", sessionId));
    });
  }

  public void cleanup()
  {

    outputConsumers.values()
      .forEach(MessageConsumer::unregister);

    outputConsumers.clear();

    hostKeyVerifier.clear();
  }


}
