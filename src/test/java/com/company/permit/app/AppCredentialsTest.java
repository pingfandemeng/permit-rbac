package com.company.permit.app;

import com.company.permit.system.app.support.AppCredentials;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppCredentialsTest {

    @Test
    void generatedAppIdHasPrefixAndFixedLength() {
        String appId = AppCredentials.newAppId();
        assertTrue(appId.matches("app_[0-9a-f]{16}"), appId);
    }

    @Test
    void generatedValuesDoNotRepeat() {
        Set<String> ids = new HashSet<>();
        Set<String> secrets = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            ids.add(AppCredentials.newAppId());
            secrets.add(AppCredentials.newSecret());
        }
        assertEquals(200, ids.size());
        assertEquals(200, secrets.size());
    }

    @Test
    void secretIsUrlSafeAndLongEnough() {
        String secret = AppCredentials.newSecret();
        assertTrue(secret.matches("[A-Za-z0-9_-]{32}"), secret);
    }

    @Test
    void hashIsStableSha256Hex() {
        String hash = AppCredentials.hash("abc");
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", hash);
        assertEquals(hash, AppCredentials.hash("abc"));
    }

    @Test
    void matchesAcceptsOnlyTheOriginalSecret() {
        String secret = AppCredentials.newSecret();
        String hash = AppCredentials.hash(secret);
        assertTrue(AppCredentials.matches(secret, hash));
        assertFalse(AppCredentials.matches(secret + "x", hash));
        assertFalse(AppCredentials.matches("", hash));
        assertFalse(AppCredentials.matches(null, hash));
        assertFalse(AppCredentials.matches(secret, null));
        assertFalse(AppCredentials.matches(secret, ""));
    }

    @Test
    void hintOnlyExposesLastFourCharacters() {
        assertEquals("****wxyz", AppCredentials.hint("abcdefghwxyz"));
        assertEquals("****", AppCredentials.hint("ab"));
        assertNotEquals("abcdefghwxyz", AppCredentials.hint("abcdefghwxyz"));
    }
}
