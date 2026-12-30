package com.motadata.websession.backend_vertx_service;

import io.vertx.core.Vertx;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Main {
  private static final Logger LOGGER = LoggerFactory.getLogger(Main.class);
  public static void main(String[] args) {
    Vertx vertx = Vertx.vertx();

    vertx.deployVerticle(new MainVerticle())
      .onFailure(err -> {
        LOGGER.error("Failed to deploy MainVerticle", err);
        System.exit(1);
      });
  }
}
