package com.company.permit.framework.config;

import org.springframework.core.io.Resource;
import org.springframework.web.servlet.resource.PathResourceResolver;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

/**
 * 静态资源未命中时，对"看起来像前端路由"的路径返回 index.html；接口、文档、监控路径和带扩展名的文件一律保持 404。
 */
public class SpaFallbackResolver extends PathResourceResolver {

    private static final List<String> RESERVED_PREFIXES = Arrays.asList(
            "api/", "actuator", "v3/", "v2/", "webjars/", "swagger-ui", "doc.html", "error");

    @Override
    public Resource getResource(String resourcePath, Resource location) throws IOException {
        Resource requested = location.createRelative(resourcePath);
        if (requested.exists() && requested.isReadable()) {
            return requested;
        }
        if (!isSpaRoute(resourcePath)) {
            return null;
        }
        Resource index = location.createRelative("index.html");
        return index.exists() && index.isReadable() ? index : null;
    }

    static boolean isSpaRoute(String resourcePath) {
        if (resourcePath == null || resourcePath.isEmpty()) {
            return false;
        }
        for (String prefix : RESERVED_PREFIXES) {
            if (resourcePath.startsWith(prefix)) {
                return false;
            }
        }
        String last = resourcePath.substring(resourcePath.lastIndexOf('/') + 1);
        return !last.contains(".");
    }
}
