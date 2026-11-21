package com.motadata.websession.modules.credentials.handler;

import com.motadata.websession.common.util.HttpUtil;
import com.motadata.websession.modules.credentials.service.CredentialService;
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
        HttpUtil.respond(ctx, 200, credentialService.list(HttpUtil.userId(ctx)));
    }

    public void handleCreate(RoutingContext ctx)
    {
        HttpUtil.respond(ctx, 201, credentialService.create(HttpUtil.userId(ctx), HttpUtil.bodyAsJson(ctx)));
    }

    public void handleGet(RoutingContext ctx)
    {
        HttpUtil.respond(ctx, 200, credentialService.get(HttpUtil.userId(ctx), HttpUtil.pathId(ctx)));
    }

    public void handleUpdate(RoutingContext ctx)
    {
        HttpUtil.respond(ctx, 200, credentialService.update(HttpUtil.userId(ctx), HttpUtil.pathId(ctx), HttpUtil.bodyAsJson(ctx)));
    }

    public void handleDelete(RoutingContext ctx)
    {
        HttpUtil.respond(ctx, 200, credentialService.delete(HttpUtil.userId(ctx), HttpUtil.pathId(ctx))
            .map(deleted -> HttpUtil.message("Credential deleted successfully")));
    }
}
