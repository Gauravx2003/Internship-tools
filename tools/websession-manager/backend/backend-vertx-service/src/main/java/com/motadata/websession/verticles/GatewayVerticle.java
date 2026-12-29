package com.motadata.websession.verticles;

import com.motadata.websession.config.AppConfig;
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
import com.motadata.websession.modules.hosts.repository.PgHostKeyRepository;
import com.motadata.websession.modules.hosts.repository.PgHostRepository;
import com.motadata.websession.modules.hosts.service.HostService;
import com.motadata.websession.modules.hosts.service.HostServiceImpl;
import com.motadata.websession.modules.keys.handler.KeyHandler;
import com.motadata.websession.modules.keys.handler.KeyRouter;
import com.motadata.websession.modules.keys.service.KeyService;
import com.motadata.websession.modules.keys.service.KeyServiceImpl;
import com.motadata.websession.persistence.DatabasePool;
import com.motadata.websession.websocket.ConnectionResolver;
import com.motadata.websession.websocket.HostKeyVerifier;
import com.motadata.websession.websocket.TerminalWebSocketHandler;
import com.motadata.websession.websocket.WebSocketAuthHandler;
import io.vertx.core.Future;
import io.vertx.core.VerticleBase;
import io.vertx.core.http.*;
import io.vertx.ext.web.Router;
import io.vertx.sqlclient.Pool;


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

  private PgHostKeyRepository hostKeyRepository;

  private HostService hostService;

  private TerminalWebSocketHandler terminalHandler;


  @Override
  public Future<?> start()
  {

    AppConfig config = AppConfig.load();

    this.dbPool = DatabasePool.create(vertx, config);

    Router appRouter = createAppRouter(config);

    ConnectionResolver connectionResolver =
      new ConnectionResolver(hostService, credentialService);

    HostKeyVerifier hostKeyVerifier =
      new HostKeyVerifier(vertx, hostKeyRepository);

    this.terminalHandler =
      new TerminalWebSocketHandler(
        vertx, connectionResolver, hostKeyVerifier);

    WebSocketAuthHandler wsAuthHandler =
      new WebSocketAuthHandler(authService, terminalHandler);

    return vertx.createHttpServer(new HttpServerOptions()
        .setMaxWebSocketFrameSize(64 * 1024)
        .setMaxWebSocketMessageSize(64 * 1024)
      )
      .webSocketHandshakeHandler(wsAuthHandler::handle)   //Handing HTTPS to Websocket upgrade
      .requestHandler(appRouter)
      .listen(config.getHttpPort())
      .onSuccess(server ->
      {
        this.httpServer = server;

        //int port = server.actualPort();

        int port = config.getHttpPort();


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

    terminalHandler.cleanup();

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
    this.hostKeyRepository = new PgHostKeyRepository(dbPool);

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

}
