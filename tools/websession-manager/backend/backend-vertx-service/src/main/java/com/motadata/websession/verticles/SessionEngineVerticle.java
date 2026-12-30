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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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

  private static final Logger LOGGER =
    LoggerFactory.getLogger(SessionEngineVerticle.class);

  private String engineBinaryPath;
  private int maxSessions;
  private int idleTimer;

  // Only touched on this verticle's event loop, so a plain list is enough
  private final List<EngineProcess> pool = new ArrayList<>();

  //Hashmap for O(1) lookup to find the prcoess mapped to a sessionId
  private final Map<String, EngineProcess> sessionToProcess = new ConcurrentHashMap<>();

  @Override
  public Future<?> start()
  {

    //Load Configs
    JsonObject config = context.config();

    this.engineBinaryPath = config.getString("engineBinaryPath");
    this.maxSessions = config.getInteger("maxSessions");
    this.idleTimer = config.getInteger("idleTimer");

    LOGGER.info("Starting session engine supervisor: maxSessionsPerProcess={}, idleTimeoutSeconds={}, binary={}",
      maxSessions, idleTimer, engineBinaryPath);

    var eventBus = vertx.eventBus();

    eventBus.<JsonObject>consumer(EventBusAddresses.ENGINE_OPEN, this::handleOpen);

    eventBus.<JsonObject>consumer(EventBusAddresses.ENGINE_INPUT, message -> forward("input", message.body()));

    eventBus.<JsonObject>consumer(EventBusAddresses.ENGINE_RESIZE, message -> forward("resize", message.body()));

    eventBus.<JsonObject>consumer(EventBusAddresses.ENGINE_CLOSE, message -> forward("close", message.body()));

    eventBus.<JsonObject>consumer(
      EventBusAddresses.ENGINE_HOST_KEY_REPLY,
      message -> forward("host_key_reply", message.body())
    );


    LOGGER.info("Session engine supervisor started");
    return Future.succeededFuture();
  }

  @Override
  public Future<?> stop()
  {

    LOGGER.info("Stopping session engine supervisor: processes={}, sessions={}", pool.size(), sessionToProcess.size());
    pool.forEach(EngineProcess::shutdown);

    pool.clear();

    LOGGER.info("Session engine supervisor stopped");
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

    LOGGER.info("Opening SSH session: sessionId={}", sessionId);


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
          LOGGER.warn("Failed to write open frame to engine: sessionId={}", sessionId, err);
          message.fail(500, err.getMessage());

        });

    } catch (Exception e)
    {
      LOGGER.error("Failed to allocate engine for sessionId={}", sessionId, e);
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

    // Never log frame contents: input and open frames may contain credentials or terminal data.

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
        LOGGER.warn("Failed to forward {} frame to engine: sessionId={}", type, sessionId, err);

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


    for (EngineProcess process : pool)
    {
      if (process.sessions.size() < maxSessions)
      {
        return process;
      }
    }

    EngineProcess fresh = new EngineProcess(vertx, engineBinaryPath, maxSessions, idleTimer, this::removeSession);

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
    LOGGER.info("SSH session closed: sessionId={}, remainingSessions={}", sessionId, process.sessions.size());

  }

  private EngineProcess find(String sessionId)
  {

    return sessionToProcess.get(sessionId);
  }


}
