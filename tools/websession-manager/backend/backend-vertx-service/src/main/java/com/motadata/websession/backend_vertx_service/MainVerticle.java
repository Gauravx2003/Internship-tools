package com.motadata.websession.backend_vertx_service;

import com.motadata.websession.config.AppConfig;
import com.motadata.websession.verticles.GatewayVerticle;
import com.motadata.websession.verticles.SessionEngineVerticle;
import io.vertx.core.DeploymentOptions;
import io.vertx.core.Future;
import io.vertx.core.VerticleBase;
import io.vertx.core.json.JsonObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Main coordinator Verticle.
 * Deploys the two independent Verticles:
 * 1. SessionEngineVerticle (Process pool, pipes, framing, EventBus)
 * 2. GatewayVerticle (HTTP REST APIs, Auth, Browser WebSocket)
 */
public class MainVerticle extends VerticleBase
{

  private static final Logger LOGGER =
    LoggerFactory.getLogger(MainVerticle.class);


  @Override
  public Future<?> start()
  {

    LOGGER.info("Starting WebSession application");

    AppConfig config = AppConfig.load();


    //config for session-engine verticle
    JsonObject engineConfig = new JsonObject()
      .put("engineBinaryPath", config.getEngineBinaryPath())
      .put("maxSessions", config.getEngineMaxSessionsPerProcess())
      .put("idleTimer", config.getIdleTimer());

    DeploymentOptions engineOptions = new DeploymentOptions()
      .setConfig(engineConfig);

    // Deploy SessionEngineVerticle first, then GatewayVerticle
    return vertx.deployVerticle(new SessionEngineVerticle(), engineOptions)
      .compose(engineDeploymentId -> {

        LOGGER.info("SessionEngineVerticle deployed: {}",
          engineDeploymentId);

        return vertx.deployVerticle(new GatewayVerticle());
      })
      .onSuccess(gatewayDeploymentId -> {
        LOGGER.info("GatewayVerticle deployed: {}",
          gatewayDeploymentId);

        LOGGER.info("WebSession application started successfully");
      })
      .onFailure(err -> {
        LOGGER.error("Failed to deploy verticles", err);
      });
  }
}
