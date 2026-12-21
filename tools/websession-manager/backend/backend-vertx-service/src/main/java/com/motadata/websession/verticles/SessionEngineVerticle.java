package com.motadata.websession.verticles;

import com.motadata.websession.config.AppConfig;
import com.motadata.websession.engine.EngineProcess;
import com.motadata.websession.eventbus.EventBusAddresses;
import io.vertx.core.Future;
import io.vertx.core.VerticleBase;
import io.vertx.core.eventbus.Message;
import io.vertx.core.json.JsonObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Verticle 2: owns the Go engine processes (a bounded number of sessions per process)
 * and moves frames between the EventBus and the processes' pipes.
 */
public class SessionEngineVerticle extends VerticleBase
{
  private AppConfig config;

  // Only touched on this verticle's event loop, so a plain list is enough
  private final List<EngineProcess> pool = new ArrayList<>();

  @Override
  public Future<?> start()
  {
    this.config = AppConfig.load();

    var eventBus = vertx.eventBus();

    eventBus.<JsonObject>consumer(EventBusAddresses.ENGINE_OPEN, this::handleOpen);

    eventBus.<JsonObject>consumer(EventBusAddresses.ENGINE_INPUT, message -> forward("input", message.body()));

    eventBus.<JsonObject>consumer(EventBusAddresses.ENGINE_RESIZE, message -> forward("resize", message.body()));

    eventBus.<JsonObject>consumer(EventBusAddresses.ENGINE_CLOSE, message -> forward("close", message.body()));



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

    EngineProcess process = null;

    try
    {
      process = pick();

      process.sessions.add(sessionId);

      process.writeToGoProcess(request.put("type", "open"));

      // ACCEPTED only means "handed to Go"; the real result arrives later as a state or error frame
      message.reply(new JsonObject().put("status", "ACCEPTED").put("sessionId", sessionId));
    }
    catch (Exception e)
    {
      if (process != null)
      {
        process.sessions.remove(sessionId);
      }

      message.fail(500, e.getMessage());
    }
  }

  /** input / resize / close: find the process of the session and write the frame. */
  private void forward(String type, JsonObject body)
  {
    String sessionId = body.getString("sessionId");

    EngineProcess process = find(sessionId);

    if (process == null)
    {
      return;   // session already closed
    }

    JsonObject frame = new JsonObject().put("type", type).put("sessionId", sessionId);

    System.out.println("Sending Frame: "+frame);

//    String encodedData = Base64.getEncoder().encodeToString(body.getString("data").getBytes(StandardCharsets.UTF_8));
//    System.out.println("Encoded Data: " + encodedData);

    switch (type)
    {
      case "input" -> frame.put("data", Base64.getEncoder().encodeToString(body.getString("data").getBytes(StandardCharsets.UTF_8)));

      case "resize" -> frame.put("cols", body.getInteger("cols")).put("rows", body.getInteger("rows"));

      //default -> { }
    }

    try
    {

      System.out.println("Writing to go process: "+frame);
      process.writeToGoProcess(frame);

    }
    catch (IOException e)
    {
      System.err.println("[ENGINE] write failed for session " + sessionId + ": " + e.getMessage());
    }
  }

  /** A live process with a free slot, otherwise a new one. */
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

    EngineProcess fresh = new EngineProcess(vertx, config.getEngineBinaryPath(), max);

    pool.add(fresh);

    return fresh;
  }

  private EngineProcess find(String sessionId)
  {
    for (EngineProcess process : pool)
    {
      if (process.sessions.contains(sessionId))
      {
        return process;
      }
    }

    return null;
  }
}
