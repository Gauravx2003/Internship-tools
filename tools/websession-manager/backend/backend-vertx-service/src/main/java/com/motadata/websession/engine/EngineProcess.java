package com.motadata.websession.engine;

import com.motadata.websession.eventbus.EventBusAddresses;
import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.json.DecodeException;
import io.vertx.core.json.JsonObject;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.*;
import java.util.function.BiConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One Go engine process, talking over stdin/stdout (one JSON frame per line).
 */
public class EngineProcess
{

  private static final Logger LOGGER = LoggerFactory.getLogger(EngineProcess.class);
  private static final Logger GO_PROCESS_LOGGER = LoggerFactory.getLogger("session-engine");

  Vertx vertx;

  private final Process process;

  private final BufferedWriter goStdin;


  // Touched by the event loop and by the reader thread, hence a concurrent set
  // Number of Sessions cuurently handled by this Process
  public final Set<String> sessions = ConcurrentHashMap.newKeySet();

  private final BiConsumer<String, EngineProcess> onSessionClosed;


  public EngineProcess(Vertx vertx, String binaryPath, int maxSessions, int idleTimer, BiConsumer<String, EngineProcess> onSessionClosed) throws IOException
  {

    Duration idle = Duration.ofSeconds(idleTimer);

    this.vertx = vertx;

    this.process = new ProcessBuilder(
      binaryPath,
      "-max", String.valueOf(maxSessions),
      "-idle", idle.toSeconds() + "s")
      .start();

    this.goStdin = new BufferedWriter(new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
    this.onSessionClosed = onSessionClosed;

    Thread reader = new Thread(() -> readFromGoProcess(vertx), "engine-reader-" + process.pid());

    reader.setDaemon(true);
    reader.start();

    Thread errorReader = new Thread(this::readProcessErrors, "engine-stderr-" + process.pid());
    errorReader.setDaemon(true);
    errorReader.start();

    LOGGER.info("Started Go session engine process: pid={}, maxSessions={}, idleTimeoutSeconds={}",
      process.pid(), maxSessions, idle.toSeconds());

  }

  /**
   * Writes one frame as a single JSON line to Go's stdin.
   */
  public Future<Void> writeToGoProcess(JsonObject frame)
  {

    return vertx.executeBlocking(() -> {

        goStdin.write(frame.encode());
        goStdin.write("\n");
        goStdin.flush();

        return null;
      }
    );
  }

  public long pid()
  {
    return process.pid();
  }

  public boolean isAlive()
  {

    return process.isAlive();
  }

  /**
   * Closing stdin gives Go an EOF, and it closes its sessions and exits by itself.
   */
  public void shutdown()
  {

    try
    {
      goStdin.close();
    } catch (IOException e)
    {
      LOGGER.warn("Failed to close session engine stdin: pid={}", process.pid(), e);
    }
  }

  /**
   * Runs on the reader thread: Go's stdout -> the session's EventBus address.
   */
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
        } catch (DecodeException e)
        {

          LOGGER.warn("Ignoring malformed JSON frame from session engine: pid={}", process.pid(), e);
          continue;
        }

        String sessionId = frame.getString("sessionId");

        vertx.eventBus().send(EventBusAddresses.clientSessionOut(sessionId), frame);

        if ("closed".equals(frame.getString("type")))
        {
          onSessionClosed.accept(sessionId, this);

        }
      }
    } catch (IOException ignored)
    {

      if (process.isAlive())
      {
        LOGGER.warn("Failed reading session engine output: pid={}", process.pid(), ignored);
      }

    }
    finally
    {

      if (!process.isAlive())
      {
        int exitCode = process.exitValue();
        if (exitCode == 0) LOGGER.info("Session engine process exited: pid={}, exitCode={}", process.pid(), exitCode);
        else LOGGER.warn("Session engine process exited unexpectedly: pid={}, exitCode={}", process.pid(), exitCode);
      }

      // The Go process is gone: tell the sessions that were still on it
      for (String sessionId : sessions)
      {
        vertx.eventBus().send(EventBusAddresses.clientSessionOut(sessionId), new JsonObject()
          .put("type", "closed")
          .put("sessionId", sessionId)
          .put("message", "engine stopped"));

        onSessionClosed.accept(sessionId, this);
      }

    }

  }

  private void readProcessErrors()
  {
    try (var reader = new BufferedReader(new InputStreamReader(process.getErrorStream(), StandardCharsets.UTF_8)))
    {
      String line;
      while ((line = reader.readLine()) != null)
      {
        String diagnostic = "Session engine: pid=" + process.pid() + ", message=" + line;
        if (line.contains("level=ERROR")) GO_PROCESS_LOGGER.error(diagnostic);
        else if (line.contains("level=WARN")) GO_PROCESS_LOGGER.warn(diagnostic);
        else if (line.contains("level=DEBUG")) GO_PROCESS_LOGGER.debug(diagnostic);
        else GO_PROCESS_LOGGER.info(diagnostic);
      }
    }
    catch (IOException e)
    {
      if (process.isAlive()) LOGGER.warn("Failed reading session engine diagnostics: pid={}", process.pid(), e);
    }
  }
}
