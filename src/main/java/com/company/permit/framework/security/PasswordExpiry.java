package com.company.permit.framework.security;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 密码过期判断。起算时间取最近一次改密时间，从未改过密码的账号（如迁移数据）回退到创建时间；
 * 两者都缺失时无法判断，按未过期处理，避免误锁账号。
 */
public final class PasswordExpiry {

    private PasswordExpiry() {
    }

    public static boolean isExpired(LocalDateTime pwdUpdateTime, LocalDateTime createTime, int expireDays, LocalDateTime now) {
        return isExpiredAt(baseMillis(pwdUpdateTime, createTime), expireDays, now);
    }

    /**
     * 登录时把起算时间写进会话，之后每次请求按最新的过期天数重新判断，因此长会话中途过期、
     * 或管理员调整过期天数，都会在下一次请求生效。
     *
     * @return 起算时间的毫秒时间戳；无法确定时为 0
     */
    public static long baseMillis(LocalDateTime pwdUpdateTime, LocalDateTime createTime) {
        LocalDateTime base = pwdUpdateTime != null ? pwdUpdateTime : createTime;
        return base == null ? 0L : base.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    /**
     * @param expireDays 小于等于 0 表示不启用密码过期
     */
    public static boolean isExpiredAt(long baseMillis, int expireDays, LocalDateTime now) {
        if (expireDays <= 0 || baseMillis <= 0) {
            return false;
        }
        LocalDateTime base = LocalDateTime.ofInstant(Instant.ofEpochMilli(baseMillis), ZoneId.systemDefault());
        return !now.isBefore(base.plusDays(expireDays));
    }
}
