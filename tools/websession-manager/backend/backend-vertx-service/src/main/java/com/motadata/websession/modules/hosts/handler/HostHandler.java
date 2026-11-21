package com.motadata.websession.modules.hosts.handler;

import com.motadata.websession.common.util.HttpUtil;
import com.motadata.websession.modules.hosts.service.HostService;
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
        HttpUtil.respond(ctx, 200, hostService.list(HttpUtil.userId(ctx)));
    }

    public void handleCreate(RoutingContext ctx)
    {
        HttpUtil.respond(ctx, 201, hostService.create(HttpUtil.userId(ctx), HttpUtil.bodyAsJson(ctx)));
    }

    public void handleGet(RoutingContext ctx)
    {
        HttpUtil.respond(ctx, 200, hostService.get(HttpUtil.userId(ctx), HttpUtil.pathId(ctx)));
    }

    public void handleUpdate(RoutingContext ctx)
    {
        HttpUtil.respond(ctx, 200, hostService.update(HttpUtil.userId(ctx), HttpUtil.pathId(ctx), HttpUtil.bodyAsJson(ctx)));
    }

    public void handleDelete(RoutingContext ctx)
    {
        HttpUtil.respond(ctx, 200, hostService.delete(HttpUtil.userId(ctx), HttpUtil.pathId(ctx))
            .map(deleted -> HttpUtil.message("Host deleted successfully")));
    }
}
