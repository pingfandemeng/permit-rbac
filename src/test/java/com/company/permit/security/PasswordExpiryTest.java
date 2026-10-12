package com.company.permit.security;

import com.company.permit.framework.security.PasswordExpiry;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordExpiryTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 12, 12, 0, 0);

    @Test
    void aPasswordChangedWithinThePeriodIsNotExpired() {
        assertFalse(PasswordExpiry.isExpired(NOW.minusDays(89), null, 90, NOW));
        assertFalse(PasswordExpiry.isExpired(NOW, null, 90, NOW));
    }

    @Test
    void aPasswordExpiresExactlyWhenThePeriodHasElapsed() {
        assertFalse(PasswordExpiry.isExpired(NOW.minusDays(90).plusSeconds(1), null, 90, NOW));
        assertTrue(PasswordExpiry.isExpired(NOW.minusDays(90), null, 90, NOW));
        assertTrue(PasswordExpiry.isExpired(NOW.minusDays(91), null, 90, NOW));
    }

    @Test
    void zeroOrNegativeDaysDisableExpiry() {
        assertFalse(PasswordExpiry.isExpired(NOW.minusDays(10000), null, 0, NOW));
        assertFalse(PasswordExpiry.isExpired(NOW.minusDays(10000), null, -5, NOW));
    }

    @Test
    void theCreateTimeIsUsedWhenThePasswordWasNeverChanged() {
        assertTrue(PasswordExpiry.isExpired(null, NOW.minusDays(120), 90, NOW));
        assertFalse(PasswordExpiry.isExpired(null, NOW.minusDays(10), 90, NOW));
    }

    @Test
    void thePasswordChangeTimeWinsOverTheCreateTime() {
        assertFalse(PasswordExpiry.isExpired(NOW.minusDays(1), NOW.minusDays(500), 90, NOW));
    }

    @Test
    void anUnknownBaseTimeNeverExpires() {
        assertFalse(PasswordExpiry.isExpired(null, null, 90, NOW));
        assertEquals(0L, PasswordExpiry.baseMillis(null, null));
    }

    @Test
    void baseMillisRoundTripsIntoTheExpiryCheck() {
        long base = PasswordExpiry.baseMillis(NOW.minusDays(91), NOW.minusDays(500));
        assertTrue(PasswordExpiry.isExpiredAt(base, 90, NOW));
        assertFalse(PasswordExpiry.isExpiredAt(base, 365, NOW));
        assertFalse(PasswordExpiry.isExpiredAt(0L, 90, NOW));
    }
}
