package com.motadata.websession.engine;

import com.motadata.websession.eventbus.EventBusAddresses;
import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.json.JsonObject;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One Go engine process, talking over stdin/stdout (one JSON frame per line).
 */
public class EngineProcess
{
  Vertx vertx;

  private final Process process;

  private final BufferedWriter goStdin;

  // Touched by the event loop and by the reader thread, hence a concurrent set
  public final Set<String> sessions = ConcurrentHashMap.newKeySet();


  public EngineProcess(Vertx vertx, String binaryPath, int maxSessions) throws IOException
  {

    File logFile = new File("debug.log");
    Duration idle = Duration.ofSeconds(5);

    System.out.println("Max Sessions are : " + maxSessions);

    this.vertx =  vertx;

    this.process = new ProcessBuilder(
      binaryPath,
      "-max", String.valueOf(maxSessions),
      "-idle", idle.toSeconds() + "s")
      .redirectError(ProcessBuilder.Redirect.appendTo(logFile))
      .start();

    this.goStdin = new BufferedWriter(new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));

    Thread reader = new Thread(() -> readFromGoProcess(vertx), "engine-reader-" + process.pid());

    reader.setDaemon(true);
    reader.start();

  }

//  public static EngineProcess start(Vertx vertx, String binaryPath, int maxSessions) throws IOException
//  {
//
//    File logFile = new File("debug.log");
//    Duration idle = Duration.ofSeconds(5);
//
//    Process process = new ProcessBuilder(
//      binaryPath,
//      "-max", String.valueOf(maxSessions),
//      "-idle", idle.toSeconds() + "s")
//      .redirectError(ProcessBuilder.Redirect.appendTo(logFile))
//      .start();
//
//    EngineProcess engineProcess = new EngineProcess(process);
//
//    Thread reader = new Thread(() -> engineProcess.readFromGoProcess(vertx), "engine-reader-" + process.pid());
//
//    reader.setDaemon(true);
//
//    reader.start();
//
//    return engineProcess;
//  }

  /** Writes one frame as a single JSON line to Go's stdin. */
  public Future<Void> writeToGoProcess(JsonObject frame) throws IOException
  {
//    goStdin.write(frame.encode());
//
//    goStdin.write("\n");
//
//    goStdin.flush();

    return vertx.executeBlocking(()->{
      goStdin.write(frame.encode());
      goStdin.write("\n");
      goStdin.flush();

      return null;
    }

    );


  }

  public boolean isAlive()
  {
    return process.isAlive();
  }

  /** Closing stdin gives Go an EOF, and it closes its sessions and exits by itself. */
  public void shutdown()
  {
    try
    {
      goStdin.close();
    }
    catch (IOException ignored)
    {
    }
  }

  /** Runs on the reader thread: Go's stdout -> the session's EventBus address. */
  private void readFromGoProcess(Vertx vertx)
  {
    try (var reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8)))
    {
      String line;

      while ((line = reader.readLine()) != null)
      {

        JsonObject frame;

        try
        {
          frame = new JsonObject(line);
        }
        catch (Exception e)
        {
          continue;
        }

        String sessionId = frame.getString("sessionId");

        if (sessionId == null || sessionId.isEmpty())
        {
          continue;   // process-level frame such as "ready"
        }

        vertx.eventBus().send(EventBusAddresses.clientSessionOut(sessionId), frame);

        if ("closed".equals(frame.getString("type")))
        {
          sessions.remove(sessionId);
        }
      }
    }
    catch (IOException ignored)
    {
    }

    // The Go process is gone: tell the sessions that were still on it
    for (String sessionId : sessions)
    {
      vertx.eventBus().send(EventBusAddresses.clientSessionOut(sessionId), new JsonObject()
        .put("type", "closed")
        .put("sessionId", sessionId)
        .put("message", "engine stopped"));
    }

    sessions.clear();
  }
}
