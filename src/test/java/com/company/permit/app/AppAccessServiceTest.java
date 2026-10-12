package com.company.permit.app;

import com.company.permit.framework.web.ErrorCode;
import com.company.permit.framework.web.ServiceException;
import com.company.permit.system.app.entity.SysApp;
import com.company.permit.system.app.mapper.SysAppMapper;
import com.company.permit.system.app.service.AppAccessService;
import com.company.permit.system.app.support.AppCacheEntry;
import com.company.permit.system.app.support.AppCredentials;
import com.company.permit.system.app.support.AppPrincipal;
import com.company.permit.system.app.support.AppRateLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AppAccessServiceTest {

    private SysAppMapper mapper;
    private StringRedisTemplate redis;
    private ValueOperations<String, String> ops;
    private AppRateLimiter limiter;
    private AppAccessService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        mapper = mock(SysAppMapper.class);
        redis = mock(StringRedisTemplate.class);
        ops = mock(ValueOperations.class);
        limiter = mock(AppRateLimiter.class);
        when(redis.opsForValue()).thenReturn(ops);
        service = new AppAccessService(mapper, redis, limiter);
    }

    private SysApp app(String status, String secret) {
        SysApp app = new SysApp();
        app.setAppId("app_1");
        app.setStatus(status);
        app.setQpsLimit(50);
        app.setSecretHash(AppCredentials.hash(secret));
        return app;
    }

    @Test
    void cacheEntryRoundTrip() {
        AppCacheEntry entry = new AppCacheEntry("0", 120, "abc");
        AppCacheEntry decoded = AppCacheEntry.decode(entry.encode());
        assertEquals("0", decoded.getStatus());
        assertEquals(120, decoded.getQpsLimit());
        assertEquals("abc", decoded.getSecretHash());
        assertNull(AppCacheEntry.decode(AppCacheEntry.ABSENT));
        assertNull(AppCacheEntry.decode("garbage"));
        assertNull(AppCacheEntry.decode("0|x|abc"));
    }

    @Test
    void missingCredentialsAreRejectedWithoutTouchingStorage() {
        ServiceException e = assertThrows(ServiceException.class, () -> service.authenticate(null, "s"));
        assertEquals(ErrorCode.A03001, e.getErrorCode());
        e = assertThrows(ServiceException.class, () -> service.authenticate("app_1", " "));
        assertEquals(ErrorCode.A03001, e.getErrorCode());
        verify(mapper, never()).selectOne(any());
    }

    @Test
    void unknownAppIsRejectedAndCachedAsAbsent() {
        when(ops.get("app:info:ghost")).thenReturn(null);
        when(mapper.selectOne(any())).thenReturn(null);
        ServiceException e = assertThrows(ServiceException.class, () -> service.authenticate("ghost", "x"));
        assertEquals(ErrorCode.A03001, e.getErrorCode());
        verify(ops).set(eq("app:info:ghost"), eq(AppCacheEntry.ABSENT), anyLong(), eq(TimeUnit.SECONDS));
    }

    @Test
    void absentCacheHitDoesNotQueryDatabase() {
        when(ops.get("app:info:ghost")).thenReturn(AppCacheEntry.ABSENT);
        assertThrows(ServiceException.class, () -> service.authenticate("ghost", "x"));
        verify(mapper, never()).selectOne(any());
    }

    @Test
    void wrongSecretIsRejectedEvenForDisabledApp() {
        when(ops.get("app:info:app_1")).thenReturn(null);
        when(mapper.selectOne(any())).thenReturn(app("1", "right"));
        ServiceException e = assertThrows(ServiceException.class, () -> service.authenticate("app_1", "wrong"));
        assertEquals(ErrorCode.A03001, e.getErrorCode());
    }

    @Test
    void disabledAppWithCorrectSecretIsForbidden() {
        when(ops.get("app:info:app_1")).thenReturn(null);
        when(mapper.selectOne(any())).thenReturn(app("1", "right"));
        ServiceException e = assertThrows(ServiceException.class, () -> service.authenticate("app_1", "right"));
        assertEquals(ErrorCode.A03002, e.getErrorCode());
    }

    @Test
    void validCredentialsReturnPrincipalAndPopulateCache() {
        when(ops.get("app:info:app_1")).thenReturn(null);
        when(mapper.selectOne(any())).thenReturn(app("0", "right"));
        AppPrincipal principal = service.authenticate(" app_1 ", "right");
        assertEquals("app_1", principal.getAppId());
        assertEquals(50, principal.getQpsLimit());
        verify(ops).set(eq("app:info:app_1"), any(String.class), anyLong(), eq(TimeUnit.SECONDS));
    }

    @Test
    void cachedEntryAvoidsDatabase() {
        AppCacheEntry entry = new AppCacheEntry("0", 10, AppCredentials.hash("right"));
        when(ops.get("app:info:app_1")).thenReturn(entry.encode());
        AppPrincipal principal = service.authenticate("app_1", "right");
        assertEquals(10, principal.getQpsLimit());
        verify(mapper, never()).selectOne(any());
    }

    @Test
    void overLimitRaises429() {
        AppPrincipal principal = new AppPrincipal("app_1", 5);
        when(limiter.tryAcquire("app_1", 5)).thenReturn(false);
        ServiceException e = assertThrows(ServiceException.class, () -> service.acquire(principal));
        assertEquals(ErrorCode.A03003, e.getErrorCode());
        assertEquals(429, e.getErrorCode().getHttpStatus());
    }

    @Test
    void withinLimitPasses() {
        AppPrincipal principal = new AppPrincipal("app_1", 5);
        when(limiter.tryAcquire("app_1", 5)).thenReturn(true);
        service.acquire(principal);
    }

    @Test
    void evictDeletesCacheKey() {
        service.evict("app_1");
        verify(redis).delete("app:info:app_1");
    }
}
