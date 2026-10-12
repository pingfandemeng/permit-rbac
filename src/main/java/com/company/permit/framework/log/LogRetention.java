package com.company.permit.framework.log;

import java.time.LocalDateTime;

public final class LogRetention {
    private LogRetention() {
    }

    public static LocalDateTime expireBefore(LocalDateTime now, int retentionDays) {
        if (retentionDays < 1) {
            throw new IllegalArgumentException("retentionDays");
        }
        return now.minusDays(retentionDays);
    }
}
