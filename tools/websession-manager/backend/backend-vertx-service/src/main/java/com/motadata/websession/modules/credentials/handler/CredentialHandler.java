package com.motadata.websession.modules.credentials.handler;

import com.motadata.websession.common.util.HttpUtil;
import com.motadata.websession.modules.credentials.service.CredentialService;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.RoutingContext;

public class CredentialHandler
{

  private final CredentialService credentialService;

  public CredentialHandler(CredentialService credentialService)
  {

    this.credentialService = credentialService;
  }

  public void handleList(RoutingContext ctx)
  {

    Long userId = HttpUtil.userId(ctx);

    credentialService.list(userId)
      .onSuccess(result -> HttpUtil.sendJson(ctx, 200, result))
      .onFailure(ctx::fail);

  }

  public void handleCreate(RoutingContext ctx)
  {


    Long userId = HttpUtil.userId(ctx);
    JsonObject payload = ctx.body().asJsonObject();

    credentialService.create(userId, payload)
      .onSuccess(result -> HttpUtil.sendJson(ctx, 201, result))
      .onFailure(ctx::fail);
  }

  public void handleGet(RoutingContext ctx)
  {

    Long userId = HttpUtil.userId(ctx);
    Long id = HttpUtil.pathId(ctx);

    credentialService.get(userId, id)
      .onSuccess(result -> HttpUtil.sendJson(ctx, 200, result))
      .onFailure(ctx::fail);
  }

  public void handleUpdate(RoutingContext ctx)
  {

    Long userId = HttpUtil.userId(ctx);
    Long id = HttpUtil.pathId(ctx);
    JsonObject payload = ctx.body().asJsonObject();

    credentialService.update(userId, id, payload)
      .onSuccess(result -> HttpUtil.sendJson(ctx, 200, result))
      .onFailure(ctx::fail);
  }

  public void handleDelete(RoutingContext ctx)
  {

    Long userId = HttpUtil.userId(ctx);
    Long id = HttpUtil.pathId(ctx);

    credentialService.delete(userId, id)
      .map(deleted -> HttpUtil.message("Credential deleted successfully"))
      .onSuccess(result -> HttpUtil.sendJson(ctx, 200, result))
      .onFailure(ctx::fail);
  }
}
