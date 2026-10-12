package com.company.permit.system.app.support;

import lombok.Getter;

/**
 * Redis 中缓存的接入方校验信息，格式 {@code status|qps|secretHash}；{@link #ABSENT} 表示库中不存在（防穿透）。
 */
@Getter
public final class AppCacheEntry {

    public static final String ABSENT = "-";

    private final String status;
    private final int qpsLimit;
    private final String secretHash;

    public AppCacheEntry(String status, int qpsLimit, String secretHash) {
        this.status = status;
        this.qpsLimit = qpsLimit;
        this.secretHash = secretHash;
    }

    public String encode() {
        return status + "|" + qpsLimit + "|" + secretHash;
    }

    /**
     * @return 解析失败或为 {@link #ABSENT} 时返回 null
     */
    public static AppCacheEntry decode(String raw) {
        if (raw == null || raw.isEmpty() || ABSENT.equals(raw)) {
            return null;
        }
        String[] parts = raw.split("\\|", 3);
        if (parts.length != 3) {
            return null;
        }
        try {
            return new AppCacheEntry(parts[0], Integer.parseInt(parts[1]), parts[2]);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
