package com.motadata.websession.websocket;

import com.motadata.websession.common.Constants;
import com.motadata.websession.modules.auth.service.AuthService;
import io.vertx.core.http.HttpHeaders;
import io.vertx.core.http.ServerWebSocket;
import io.vertx.core.http.ServerWebSocketHandshake;

import java.util.UUID;

public class WebSocketAuthHandler
{

  private final AuthService authService;

  private final TerminalWebSocketHandler terminalHandler;

  public WebSocketAuthHandler(AuthService authService, TerminalWebSocketHandler terminalHandler)
  {

    this.authService = authService;
    this.terminalHandler = terminalHandler;
  }

  public void handle(ServerWebSocketHandshake handshake)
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
            terminalHandler.handleTerminalWebSocket(userId, sessionId, ws);
          });
      }).onFailure(err -> {
        handshake.reject(403);
      });
  }

  private String extractWebSocketToken(ServerWebSocketHandshake handshake)
  {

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

}
