package com.company.permit.system.app.support;

import com.company.permit.framework.cache.CacheKeys;
import com.company.permit.system.app.vo.AppStatVO;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 按 appId 的固定 1 秒窗口限流，计数与调用统计在同一段 Lua 中原子完成，所有实例共享 Redis，因此上限为集群维度。
 */
@Component
@RequiredArgsConstructor
public class AppRateLimiter {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final long STAT_TTL_SECONDS = 8L * 24 * 3600;

    private static final DefaultRedisScript<Long> ACQUIRE = new DefaultRedisScript<>(
            "local c = redis.call('INCR', KEYS[1])\n"
                    + "if c == 1 then redis.call('EXPIRE', KEYS[1], 2) end\n"
                    + "local field = 'calls'\n"
                    + "local allowed = 1\n"
                    + "if c > tonumber(ARGV[1]) then field = 'limited'; allowed = 0 end\n"
                    + "redis.call('HINCRBY', KEYS[2], field, 1)\n"
                    + "redis.call('EXPIRE', KEYS[2], tonumber(ARGV[2]))\n"
                    + "return allowed",
            Long.class);

    private final StringRedisTemplate redis;

    public boolean tryAcquire(String appId, int qpsLimit) {
        long now = System.currentTimeMillis();
        String rateKey = CacheKeys.appRate(appId, now / 1000);
        String statKey = CacheKeys.appStat(appId, LocalDate.now().format(DAY));
        Long allowed = redis.execute(ACQUIRE, Arrays.asList(rateKey, statKey),
                String.valueOf(qpsLimit), String.valueOf(STAT_TTL_SECONDS));
        return allowed != null && allowed == 1L;
    }

    public AppStatVO today(String appId) {
        return statOf(appId, LocalDate.now());
    }

    public List<AppStatVO> recent(String appId, int days) {
        List<AppStatVO> list = new ArrayList<>();
        LocalDate today = LocalDate.now();
        for (int i = days - 1; i >= 0; i--) {
            list.add(statOf(appId, today.minusDays(i)));
        }
        return Collections.unmodifiableList(list);
    }

    private AppStatVO statOf(String appId, LocalDate date) {
        String day = date.format(DAY);
        Map<Object, Object> map = redis.opsForHash().entries(CacheKeys.appStat(appId, day));
        return new AppStatVO(date.toString(), toLong(map.get("calls")), toLong(map.get("limited")));
    }

    private long toLong(Object v) {
        if (v == null) {
            return 0L;
        }
        try {
            return Long.parseLong(v.toString());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }
}
