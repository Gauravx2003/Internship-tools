package com.motadata.websession.modules.hosts.handler;

import com.motadata.websession.common.Constants;
import com.motadata.websession.common.util.HttpUtil;
import com.motadata.websession.modules.hosts.service.HostService;
import io.vertx.core.Future;
import io.vertx.core.http.HttpHeaders;
import io.vertx.core.json.Json;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.RoutingContext;

public class HostHandler
{

  private final HostService hostService;

  public HostHandler(HostService hostService)
  {

    this.hostService = hostService;
  }

  public void handleList(RoutingContext ctx)
  {

    Long userId = HttpUtil.userId(ctx);

    hostService.list(userId)
      .onSuccess(result -> HttpUtil.sendJson(ctx,200,result))
      .onFailure(ctx::fail);
  }


  public void handleCreate(RoutingContext ctx)
  {
    //HttpUtil.respond(ctx, 201, hostService.create(HttpUtil.userId(ctx), HttpUtil.bodyAsJson(ctx)));
    Long userId = HttpUtil.userId(ctx);
    JsonObject payload = HttpUtil.bodyAsJson(ctx);

    hostService.create(userId, payload)
      .onSuccess(result -> HttpUtil.sendJson(ctx, 201, result))
      .onFailure(ctx::fail);


  }

  public void handleGet(RoutingContext ctx)
  {
    //HttpUtil.respond(ctx, 200, hostService.get(HttpUtil.userId(ctx), HttpUtil.pathId(ctx)));
    Long userId = HttpUtil.userId(ctx);
    Long id = HttpUtil.pathId(ctx);

    hostService.get(userId, id)
      .onSuccess(result -> HttpUtil.sendJson(ctx, 200, result))
      .onFailure(ctx::fail);

  }

  public void handleUpdate(RoutingContext ctx)
  {
    //HttpUtil.respond(ctx, 200, hostService.update(HttpUtil.userId(ctx), HttpUtil.pathId(ctx), HttpUtil.bodyAsJson(ctx)));
    Long userId = HttpUtil.userId(ctx);
    Long id = HttpUtil.pathId(ctx);
    JsonObject payload = HttpUtil.bodyAsJson(ctx);

    hostService.update(userId, id, payload)
      .onSuccess(result -> HttpUtil.sendJson(ctx, 200, result))
      .onFailure(ctx::fail);
  }

  public void handleDelete(RoutingContext ctx)
  {

    Long userId = HttpUtil.userId(ctx);
    Long id = HttpUtil.pathId(ctx);

    hostService.delete(userId, id)
      .map(deleted->HttpUtil.message("Host Deleted Successfully"))
      .onSuccess(result -> HttpUtil.sendJson(ctx,200, result))
      .onFailure(ctx::fail);

  }
}
