package com.company.permit.system.app.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.company.permit.framework.cache.CacheKeys;
import com.company.permit.framework.web.Constants;
import com.company.permit.framework.web.ErrorCode;
import com.company.permit.framework.web.ServiceException;
import com.company.permit.system.app.entity.SysApp;
import com.company.permit.system.app.mapper.SysAppMapper;
import com.company.permit.system.app.support.AppCacheEntry;
import com.company.permit.system.app.support.AppCredentials;
import com.company.permit.system.app.support.AppPrincipal;
import com.company.permit.system.app.support.AppRateLimiter;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.concurrent.TimeUnit;

/**
 * 接入方在 /api/auth/check 上的凭证校验与限流。先校验 appSecret 再判断停用状态，避免通过错误码探测 appId 是否存在。
 */
@Service
@RequiredArgsConstructor
public class AppAccessService {

    private static final long CACHE_TTL_SECONDS = 60;
    private static final long ABSENT_TTL_SECONDS = 30;

    private final SysAppMapper appMapper;
    private final StringRedisTemplate redis;
    private final AppRateLimiter rateLimiter;

    public AppPrincipal authenticate(String appId, String appSecret) {
        if (!StringUtils.hasText(appId) || !StringUtils.hasText(appSecret)) {
            throw new ServiceException(ErrorCode.A03001);
        }
        AppCacheEntry entry = load(appId.trim());
        if (entry == null || !AppCredentials.matches(appSecret, entry.getSecretHash())) {
            throw new ServiceException(ErrorCode.A03001);
        }
        if (!Constants.STATUS_NORMAL.equals(entry.getStatus())) {
            throw new ServiceException(ErrorCode.A03002);
        }
        return new AppPrincipal(appId.trim(), entry.getQpsLimit());
    }

    public void acquire(AppPrincipal principal) {
        if (!rateLimiter.tryAcquire(principal.getAppId(), principal.getQpsLimit())) {
            throw new ServiceException(ErrorCode.A03003);
        }
    }

    public void evict(String appId) {
        redis.delete(CacheKeys.appInfo(appId));
    }

    private AppCacheEntry load(String appId) {
        String key = CacheKeys.appInfo(appId);
        String cached = redis.opsForValue().get(key);
        if (cached != null) {
            return AppCacheEntry.decode(cached);
        }
        SysApp app = appMapper.selectOne(new LambdaQueryWrapper<SysApp>().eq(SysApp::getAppId, appId));
        if (app == null) {
            redis.opsForValue().set(key, AppCacheEntry.ABSENT, ABSENT_TTL_SECONDS, TimeUnit.SECONDS);
            return null;
        }
        AppCacheEntry entry = new AppCacheEntry(app.getStatus(), app.getQpsLimit(), app.getSecretHash());
        redis.opsForValue().set(key, entry.encode(), CACHE_TTL_SECONDS, TimeUnit.SECONDS);
        return entry;
    }
}
