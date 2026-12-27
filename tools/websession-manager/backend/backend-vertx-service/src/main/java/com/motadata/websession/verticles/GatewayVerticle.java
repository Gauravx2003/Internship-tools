package com.motadata.websession.verticles;

import com.motadata.websession.common.Constants;
import com.motadata.websession.common.util.JsonUtil;
import com.motadata.websession.config.AppConfig;
import com.motadata.websession.eventbus.EventBusAddresses;
import com.motadata.websession.http.AppRouter;
import com.motadata.websession.middleware.SessionAuthMiddleware;
import com.motadata.websession.modules.auth.handler.AuthHandler;
import com.motadata.websession.modules.auth.handler.AuthRouter;
import com.motadata.websession.modules.auth.repository.PgRefreshTokenRepository;
import com.motadata.websession.modules.auth.repository.PgUserRepository;
import com.motadata.websession.modules.auth.repository.RefreshTokenRepository;
import com.motadata.websession.modules.auth.repository.UserRepository;
import com.motadata.websession.modules.auth.service.AuthService;
import com.motadata.websession.modules.auth.service.AuthServiceImpl;
import com.motadata.websession.modules.credentials.handler.CredentialHandler;
import com.motadata.websession.modules.credentials.handler.CredentialRouter;
import com.motadata.websession.modules.credentials.repository.CredentialRepository;
import com.motadata.websession.modules.credentials.repository.PgCredentialRepository;
import com.motadata.websession.modules.credentials.service.CredentialService;
import com.motadata.websession.modules.credentials.service.CredentialServiceImpl;
import com.motadata.websession.modules.hosts.handler.HostHandler;
import com.motadata.websession.modules.hosts.handler.HostRouter;
import com.motadata.websession.modules.hosts.repository.HostRepository;
import com.motadata.websession.modules.hosts.repository.PgHostRepository;
import com.motadata.websession.modules.hosts.service.HostService;
import com.motadata.websession.modules.hosts.service.HostServiceImpl;
import com.motadata.websession.modules.keys.handler.KeyHandler;
import com.motadata.websession.modules.keys.handler.KeyRouter;
import com.motadata.websession.modules.keys.service.KeyService;
import com.motadata.websession.modules.keys.service.KeyServiceImpl;
import com.motadata.websession.persistence.DatabasePool;
import io.vertx.core.Future;
import io.vertx.core.VerticleBase;
import io.vertx.core.eventbus.MessageConsumer;
import io.vertx.core.http.*;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.Router;
import io.vertx.sqlclient.Pool;
import netscape.javascript.JSObject;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Verticle 1: HTTP server, REST APIs and auth, and the browser terminal WebSocket
 * (bridged to the SessionEngineVerticle over the EventBus).
 */
public class GatewayVerticle extends VerticleBase
{

  private Pool dbPool;

  private HttpServer httpServer;

  private AuthService authService;

  private CredentialService credentialService;

  private HostService hostService;

  // sessionId -> consumer of that session's engine output. Only touched on this event loop.
  private final Map<String, MessageConsumer<JsonObject>> outputConsumers = new HashMap<>();

  @Override
  public Future<?> start()
  {

    AppConfig config = AppConfig.load();

    this.dbPool = DatabasePool.create(vertx, config);

    Router appRouter = createAppRouter(config);

    //setUpWebSocketHandler(appRouter);

    return vertx.createHttpServer(new HttpServerOptions()
        .setMaxWebSocketFrameSize(64 * 1024)
        .setMaxWebSocketMessageSize(64 * 1024)
      )
      .webSocketHandshakeHandler(this::handleWebSocketHandshake)// ek frame
      .requestHandler(appRouter)
      .listen(config.getHttpPort())
      .onSuccess(server ->
      {
        this.httpServer = server;

        int port = server.actualPort();


        System.out.println("===================================================");
        System.out.println(" 🌐 GATEWAY VERTICLE RUNNING");
        System.out.println(" --------------------------------------------------");
        System.out.println(" 🚀 Port:               " + port);
        System.out.println(" 🏥 Health Check:       http://localhost:" + port + "/health");
        System.out.println(" 🔌 Terminal WS:        ws://localhost:" + port + "/ws/terminal/:sessionId");
        System.out.println("===================================================");
      })
      .onFailure(err -> System.err.println("Failed to start HTTP server: " + err.getMessage()));
  }

  @Override
  public Future<?> stop()
  {

    outputConsumers.values().forEach(MessageConsumer::unregister);

    outputConsumers.clear();

    Future<Void> serverFuture = httpServer != null ? httpServer.close() : Future.succeededFuture();

    Future<Void> dbFuture = dbPool != null ? dbPool.close() : Future.succeededFuture();

    return Future.all(serverFuture, dbFuture);
  }

  /**
   * Wires all REST dependencies and returns the application router.
   */
  private Router createAppRouter(AppConfig config)
  {
    // Repositories
    UserRepository userRepository = new PgUserRepository(dbPool);
    CredentialRepository credentialRepository = new PgCredentialRepository(dbPool);
    HostRepository hostRepository = new PgHostRepository(dbPool);
    RefreshTokenRepository refreshTokenRepository = new PgRefreshTokenRepository(dbPool);

    // Services
    this.authService = new AuthServiceImpl(vertx, userRepository, refreshTokenRepository, config);
    this.credentialService = new CredentialServiceImpl(vertx, credentialRepository, config);
    this.hostService = new HostServiceImpl(hostRepository, credentialService);
    KeyService keyService = new KeyServiceImpl(vertx, credentialService);

    // Middleware
    SessionAuthMiddleware sessionAuthMiddleware = new SessionAuthMiddleware(authService);

    // Handlers
    AuthHandler authHandler = new AuthHandler(authService, config);
    CredentialHandler credentialHandler = new CredentialHandler(credentialService);
    HostHandler hostHandler = new HostHandler(hostService);
    KeyHandler keyHandler = new KeyHandler(keyService);

    // Sub routers
    AuthRouter authRouter = new AuthRouter(authHandler, sessionAuthMiddleware);
    CredentialRouter credentialRouter = new CredentialRouter(credentialHandler, sessionAuthMiddleware);
    HostRouter hostRouter = new HostRouter(hostHandler, sessionAuthMiddleware);
    KeyRouter keyRouter = new KeyRouter(keyHandler, sessionAuthMiddleware);

    return AppRouter.create(vertx, authRouter, hostRouter, credentialRouter, keyRouter);
  }


  private void handleWebSocketHandshake(ServerWebSocketHandshake handshake)
  {

    if (!handshake.path().startsWith("/ws/terminal"))
    {
      handshake.reject(404);
      return;
    }

    String origin = handshake.headers().get("Origin");

    if (origin != null && !origin.equals(System.getenv("ALLOWED_ORIGIN")))
    {
      handshake.reject(403);
      return;
    }

    String accessToken = extractWebSocketToken(handshake);

    authService.authenticate(accessToken)
      .onSuccess(user -> {
        Long userId = user.getLong(Constants.ID);

        String sessionId = UUID.randomUUID().toString();

        handshake.accept()
          .onSuccess(ws -> {
            handleTerminalWebSocket(userId, sessionId, ws);
          });
      }).onFailure(err -> {
        handshake.reject(403);
      });
  }

  private String extractWebSocketToken(ServerWebSocketHandshake handshake)
  {

    String authorization = handshake.headers().get(HttpHeaders.AUTHORIZATION);

    if (authorization != null
      && authorization.regionMatches(true, 0, Constants.BEARER_PREFIX,
      0, Constants.BEARER_PREFIX.length()))
    {
      return authorization.substring(Constants.BEARER_PREFIX.length()).trim();
    }

    String cookies = handshake.headers().get(HttpHeaders.COOKIE);

    if (cookies != null)
    {
      for (String cookie : cookies.split(";"))
      {
        String[] parts = cookie.trim().split("=", 2);

        if (parts.length == 2 && Constants.AUTH_COOKIE_NAME.equals(parts[0]))
        {
          return parts[1];
        }
      }
    }

    return null;
  }


  /**
   * Bridges one browser WebSocket to the EventBus.
   */
  private void handleTerminalWebSocket(Long userId, String sessionId, ServerWebSocket ws)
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
    MessageConsumer<JsonObject> consumer = vertx.eventBus().consumer(EventBusAddresses.clientSessionOut(sessionId), message ->
    {
      JsonObject frame = message.body();

      ws.writeTextMessage(frame.encode());

      if ("closed".equals(frame.getString("type")))
      {

        ws.close((short) 1000, "Received Exit status from remote SSH shell");
      }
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

//          case "open" -> {
//            vertx.eventBus().request(EventBusAddresses.ENGINE_OPEN, new JsonObject()
//              .put("sessionId", sessionId)
//              .put("host", json.getString("host"))
//              .put("port", json.getInteger("port", 22))
//              .put("username", json.getString("username"))
//              .put("password", json.getString("password"))
//              .put("cols", json.getInteger("cols", 80))
//              .put("rows", json.getInteger("rows", 24)))
//            .onFailure(err -> ws.writeTextMessage(new JsonObject()
//              .put("type", "error")
//              .put("sessionId", sessionId)
//              .put("message", String.valueOf(err.getMessage()))
//              .encode()));
//          }

          case "open" ->
          {

            Future.succeededFuture(json)
              .compose(request -> resolveConnection(userId, request)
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

      if (removed != null)
      {
        removed.unregister();
      }

      vertx.eventBus().send(EventBusAddresses.ENGINE_CLOSE, new JsonObject().put("sessionId", sessionId));
    });
  }


  //Helper methods for connection

  private Future<JsonObject> validateConnection(JsonObject json)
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

  private Future<JsonObject> resolveCredential(Long userId, JsonObject json)
  {

    Long credentialId;

    try
    {
      credentialId = JsonUtil.optionalId(json, Constants.CREDENTIAL_ID);
    } catch (IllegalArgumentException e)
    {
      return Future.failedFuture(e.getMessage());
    }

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

  private Future<JsonObject> resolveConnection(Long userId, JsonObject json)
  {

    Long hostId;

    try
    {
      hostId = JsonUtil.optionalId(json, "host.id");
    } catch (IllegalArgumentException e)
    {
      return Future.failedFuture(e.getMessage());
    }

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
