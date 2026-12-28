package com.motadata.websession.verticles;

import com.motadata.websession.common.Constants;
import com.motadata.websession.config.AppConfig;
import com.motadata.websession.engine.EngineProcess;
import com.motadata.websession.eventbus.EventBusAddresses;
import io.vertx.core.Context;
import io.vertx.core.Future;
import io.vertx.core.VerticleBase;
import io.vertx.core.eventbus.Message;
import io.vertx.core.eventbus.MessageConsumer;
import io.vertx.core.json.Json;
import io.vertx.core.json.JsonObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Verticle 2: owns the Go engine processes (a bounded number of sessions per process)
 * and moves frames between the EventBus and the processes' pipes.
 */
public class SessionEngineVerticle extends VerticleBase
{

  private AppConfig config;

  // Only touched on this verticle's event loop, so a plain list is enough
  private final List<EngineProcess> pool = new ArrayList<>();

  //Hashmap for O(1) lookup to find the prcoess mapped to a sessionId
  private final Map<String, EngineProcess> sessionToProcess = new ConcurrentHashMap<>();

  @Override
  public Future<?> start()
  {

    this.config = AppConfig.load();

    var eventBus = vertx.eventBus();

    eventBus.<JsonObject>consumer(EventBusAddresses.ENGINE_OPEN, this::handleOpen);

    eventBus.<JsonObject>consumer(EventBusAddresses.ENGINE_INPUT, message -> forward("input", message.body()));

    eventBus.<JsonObject>consumer(EventBusAddresses.ENGINE_RESIZE, message -> forward("resize", message.body()));

    eventBus.<JsonObject>consumer(EventBusAddresses.ENGINE_CLOSE, message -> forward("close", message.body()));

    eventBus.<JsonObject>consumer(
      EventBusAddresses.ENGINE_HOST_KEY_REPLY,
      message -> forward("host_key_reply", message.body())
    );


    return Future.succeededFuture();
  }

  @Override
  public Future<?> stop()
  {

    pool.forEach(EngineProcess::shutdown);

    pool.clear();

    return Future.succeededFuture();
  }

  private void handleOpen(Message<JsonObject> message)
  {

    JsonObject request = message.body();

    String sessionId = request.getString("sessionId");

    if (sessionId == null || sessionId.isBlank())
    {
      message.fail(400, "sessionId is required");

      return;
    }

    EngineProcess process;

    try
    {
      process = pick();

      registerSession(sessionId, process);

      JsonObject frame = request.copy().put("type", "open");

      process.writeToGoProcess(frame)
        .onSuccess(res ->
        {

          // ACCEPTED only means "handed to Go"; the real result arrives later as a state or error frame
          message.reply(new JsonObject().put("status", "ACCEPTED").put("sessionId", sessionId));

        }).onFailure(err ->
        {

          removeSession(sessionId, process);
          message.fail(500, err.getMessage());

        });

    } catch (Exception e)
    {
      message.fail(500, e.getMessage());
    }
  }

  /**
   * input / resize / close: find the process of the session and write the frame.
   */
  private void forward(String type, JsonObject body)
  {

    String sessionId = body.getString("sessionId");

    EngineProcess process = find(sessionId);

    if (process == null)
    {
      return;   // session already closed
    }

    JsonObject frame = new JsonObject().put("type", type).put("sessionId", sessionId);

    if ("host_key_reply".equals(type))
    {
      System.out.println("[ENGINE] Sending: " + frame.encode());
    }

    switch (type)
    {
      case "input" -> frame.put("data", body.getString("data"));

      case "resize" -> frame.put("cols", body.getInteger("cols")).put("rows", body.getInteger("rows"));

      case "host_key_reply" -> frame.put("accepted",
        body.getBoolean("accepted", false));

      default ->
      {
      }
    }

    process.writeToGoProcess(frame)
      .onFailure(err ->
      {
        System.err.println("[ENGINE] write failed for session " + sessionId + ": " + err.getMessage());

        vertx.eventBus().send(EventBusAddresses.clientSessionOut(sessionId), new JsonObject()
          .put("type", "error")
          .put("sessionId", sessionId)
          .put("message", "Engine write failed"));

      });

  }

  /**
   * A live process with a free slot, otherwise a new one.
   */
  private EngineProcess pick() throws IOException
  {

    pool.removeIf(process -> !process.isAlive());

    int max = config.getEngineMaxSessionsPerProcess();

    for (EngineProcess process : pool)
    {
      if (process.sessions.size() < max)
      {
        return process;
      }
    }

    EngineProcess fresh = new EngineProcess(vertx, config.getEngineBinaryPath(), max, config.getIdleTimer(), this::removeSession);

    pool.add(fresh);

    return fresh;
  }


  private void registerSession(String sessionId, EngineProcess process)
  {

    process.sessions.add(sessionId);

    sessionToProcess.put(sessionId, process);
  }

  private void removeSession(String sessionId, EngineProcess process)
  {

    process.sessions.remove(sessionId);

    sessionToProcess.remove(sessionId, process);

  }

  private EngineProcess find(String sessionId)
  {

    return sessionToProcess.get(sessionId);
  }


}
