package com.company.permit.monitor;

import com.company.permit.framework.log.LogRetention;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class LogRetentionTest {

    @Test
    public void expireBefore_保留30天() {
        LocalDateTime now = LocalDateTime.of(2026, 10, 12, 8, 0);
        assertEquals(LocalDateTime.of(2026, 9, 12, 8, 0), LogRetention.expireBefore(now, 30));
    }

    @Test
    public void expireBefore_非法天数拒绝() {
        assertThrows(IllegalArgumentException.class,
                () -> LogRetention.expireBefore(LocalDateTime.now(), 0));
    }
}
