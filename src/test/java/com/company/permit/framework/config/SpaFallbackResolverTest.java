package com.company.permit.framework.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpaFallbackResolverTest {

    @Test
    void frontendRoutesFallBackToIndex() {
        assertTrue(SpaFallbackResolver.isSpaRoute("system/user"));
        assertTrue(SpaFallbackResolver.isSpaRoute("dashboard"));
        assertTrue(SpaFallbackResolver.isSpaRoute("monitor/loginlog"));
    }

    @Test
    void reservedPrefixesAndFilesAreNotRoutes() {
        assertFalse(SpaFallbackResolver.isSpaRoute(""));
        assertFalse(SpaFallbackResolver.isSpaRoute("api/system/user"));
        assertFalse(SpaFallbackResolver.isSpaRoute("api/unknown"));
        assertFalse(SpaFallbackResolver.isSpaRoute("actuator/health"));
        assertFalse(SpaFallbackResolver.isSpaRoute("v3/api-docs"));
        assertFalse(SpaFallbackResolver.isSpaRoute("webjars/x/y"));
        assertFalse(SpaFallbackResolver.isSpaRoute("doc.html"));
        assertFalse(SpaFallbackResolver.isSpaRoute("assets/missing.js"));
        assertFalse(SpaFallbackResolver.isSpaRoute("favicon.ico"));
    }

    @Test
    void existingFileWinsOverFallback() throws Exception {
        SpaFallbackResolver resolver = new SpaFallbackResolver();
        Resource location = new ClassPathResource("db/migration/");
        Resource hit = resolver.getResource("V1.0.0__init_schema.sql", location);
        assertNotNull(hit);
    }

    @Test
    void missingIndexKeepsNotFound() throws Exception {
        SpaFallbackResolver resolver = new SpaFallbackResolver();
        Resource location = new ClassPathResource("definitely-not-here/");
        assertNull(resolver.getResource("system/user", location));
        assertNull(resolver.getResource("api/system/user", location));
    }
}
