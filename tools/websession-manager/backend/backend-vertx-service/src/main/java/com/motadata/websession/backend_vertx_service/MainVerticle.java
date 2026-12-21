package com.motadata.websession.backend_vertx_service;

import com.motadata.websession.verticles.GatewayVerticle;
import com.motadata.websession.verticles.SessionEngineVerticle;
import io.vertx.core.Future;
import io.vertx.core.VerticleBase;

/**
 * Main coordinator Verticle.
 * Deploys the two independent Verticles:
 * 1. SessionEngineVerticle (Process pool, pipes, framing, EventBus)
 * 2. GatewayVerticle (HTTP REST APIs, Auth, Browser WebSocket)
 */
public class MainVerticle extends VerticleBase {

    @Override
    public Future<?> start() {
        System.out.println("Starting WebSession Application - Deploying Verticles...");

        // Deploy SessionEngineVerticle first, then GatewayVerticle
        return vertx.deployVerticle(new SessionEngineVerticle())
            .compose(engineDeploymentId -> {
                System.out.println("✓ SessionEngineVerticle deployed: " + engineDeploymentId);
                return vertx.deployVerticle(new GatewayVerticle());
            })
            .onSuccess(gatewayDeploymentId -> {
                System.out.println("✓ GatewayVerticle deployed: " + gatewayDeploymentId);
                System.out.println("🚀 WebSession Application started successfully!");
            })
            .onFailure(err -> {
                System.err.println("❌ Failed to deploy verticles: " + err.getMessage());
            });
    }
}
