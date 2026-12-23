package com.motadata.websession.eventbus;

/**
 * EventBus addresses between GatewayVerticle and SessionEngineVerticle.
 * Every Gateway -> Engine message carries its "sessionId" in the body.
 */
public final class EventBusAddresses
{
  private EventBusAddresses()
  {
  }

  // Gateway -> Engine
  public static final String ENGINE_OPEN = "engine.open";

  public static final String ENGINE_INPUT = "engine.input";

  public static final String ENGINE_RESIZE = "engine.resize";

  public static final String ENGINE_CLOSE = "engine.close";

  public static final String ENGINE_HOST_KEY_REPLY = "engine.host.key.reply";

  // Engine -> Gateway: every frame of a session (state, output, error, closed)
  private static final String CLIENT_OUT_PREFIX = "client.out.";



  public static String clientSessionOut(String sessionId)
  {
    return CLIENT_OUT_PREFIX + sessionId;
  }
}
