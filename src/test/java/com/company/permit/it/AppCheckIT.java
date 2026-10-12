package com.company.permit.it;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static com.company.permit.it.ItFixtures.IT_ALL;
import static com.company.permit.it.ItFixtures.IT_DEPT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 接入方：/api/auth/check 的凭证校验、停用/重置/删除即时生效、按 appId 限流（429）与调用统计。
 */
class AppCheckIT extends AbstractApiIT {

    private static final AtomicInteger SEQ = new AtomicInteger();

    private String userToken;

    @BeforeAll
    void loginOnce() {
        tokenOf("admin");
        userToken = tokenOf(IT_DEPT);
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM sys_app WHERE app_name LIKE 'it-%'");
        Set<String> keys = redis.keys("app:*");
        if (keys != null && !keys.isEmpty()) {
            redis.delete(keys);
        }
    }

    // ---------------------------------------------------------------- 凭证校验

    @Test
    void missingOrPartialCredentialsAreRejected() {
        App app = createApp(100);
        assertFail(check(null, null), 401, "A03001");
        assertFail(check(app.appId, null), 401, "A03001");
        assertFail(check(null, app.secret), 401, "A03001");
        assertFail(check("", ""), 401, "A03001");
    }

    @Test
    void wrongSecretAndUnknownAppAreIndistinguishable() {
        App app = createApp(100);
        Resp wrongSecret = check(app.appId, "not-the-secret");
        Resp unknownApp = check("app_0000000000000000", app.secret);
        assertFail(wrongSecret, 401, "A03001");
        assertFail(unknownApp, 401, "A03001");
        assertEquals(wrongSecret.body.path("msg").asText(), unknownApp.body.path("msg").asText());
    }

    @Test
    void aDisabledAppWithTheWrongSecretLearnsNothingAboutItsState() {
        App app = createApp(100);
        setStatus(app, "1");
        assertFail(check(app.appId, "not-the-secret"), 401, "A03001");
        assertFail(check(app.appId, app.secret), 403, "A03002");
    }

    @Test
    void validAppCredentialsStillNeedAValidUserToken() {
        App app = createApp(100);
        assertFail(checkWithToken(app, null), 401, "A01001");
        assertFail(checkWithToken(app, "forged-token"), 401, "A01001");

        Resp ok = checkWithToken(app, userToken);
        assertOk(ok);
        assertEquals(IT_DEPT, ok.data().path("username").asText());
        assertTrue(ok.data().path("permissions").isArray());
    }

    @Test
    void disablingAnAppTakesEffectImmediatelyAndCanBeUndone() {
        App app = createApp(100);
        assertOk(checkWithToken(app, userToken));

        setStatus(app, "1");
        assertFail(checkWithToken(app, userToken), 403, "A03002");

        setStatus(app, "0");
        assertOk(checkWithToken(app, userToken));
    }

    @Test
    void resettingTheSecretInvalidatesTheOldOneAtOnce() {
        App app = createApp(100);
        assertOk(checkWithToken(app, userToken));
        String oldSecret = app.secret;
        String oldHash = hashOf(app);

        Resp reset = put("admin", "/api/system/app/" + app.id + "/secret", null);
        assertOk(reset);
        String newSecret = reset.data().path("appSecret").asText();
        assertFalse(newSecret.isEmpty());
        assertNotEquals(oldSecret, newSecret);
        assertEquals(app.appId, reset.data().path("appId").asText());

        assertFail(check(app.appId, oldSecret, userToken), 401, "A03001");
        assertOk(check(app.appId, newSecret, userToken));
        assertNotEquals(oldHash, hashOf(app));
    }

    @Test
    void theSecretIsOnlyStoredAsAHashAndNeverListed() {
        App app = createApp(100);
        String stored = hashOf(app);
        assertEquals(64, stored.length());
        assertNotEquals(app.secret, stored);
        assertFalse(stored.contains(app.secret));

        Resp list = get("admin", "/api/system/app?pageNum=1&pageSize=50&appName=it-");
        assertOk(list);
        String raw = list.body.toString();
        assertFalse(raw.contains(app.secret), "列表不应返回明文密钥");
        assertFalse(raw.contains(stored), "列表不应返回密钥摘要");
        assertFalse(raw.contains("secretHash"));
        assertFalse(raw.contains("\"appSecret\""));
        JsonNode row = list.data().path("rows").get(0);
        assertTrue(row.path("secretHint").asText().startsWith("****"));
    }

    @Test
    void aDeletedAppCanNoLongerCallCheck() {
        App app = createApp(100);
        assertOk(checkWithToken(app, userToken));

        assertOk(delete("admin", "/api/system/app/" + app.id));
        assertFail(checkWithToken(app, userToken), 401, "A03001");

        Resp list = get("admin", "/api/system/app?pageNum=1&pageSize=50&appName=" + app.name);
        assertOk(list);
        assertEquals(0, list.data().path("rows").size());
    }

    // ---------------------------------------------------------------- 限流

    @Test
    void callsAboveTheQpsLimitGet429WithRetryAfterAndStatsAreRecorded() throws Exception {
        int limit = 3;
        int attempts = 8;
        App app = createApp(limit);

        boolean verified = false;
        for (int round = 0; round < 4 && !verified; round++) {
            clearAppCounters(app);
            alignToSecondStart();
            long window = System.currentTimeMillis() / 1000;
            List<Resp> responses = new ArrayList<>();
            for (int i = 0; i < attempts; i++) {
                responses.add(checkWithToken(app, userToken));
            }
            if (System.currentTimeMillis() / 1000 != window) {
                continue;
            }
            verified = true;
            for (int i = 0; i < attempts; i++) {
                if (i < limit) {
                    assertOk(responses.get(i));
                } else {
                    Resp limited = responses.get(i);
                    assertFail(limited, 429, "A03003");
                    assertEquals("1", limited.header("Retry-After"));
                    assertEquals(String.valueOf(limit), limited.header("X-RateLimit-Limit"));
                }
            }
            JsonNode today = get("admin", "/api/system/app/" + app.id + "/stats?days=1").data().get(0);
            assertEquals(limit, today.path("calls").asInt());
            assertEquals(attempts - limit, today.path("limited").asInt());
            JsonNode row = get("admin", "/api/system/app?pageNum=1&pageSize=10&appName=" + app.name).data().path("rows").get(0);
            assertEquals(limit, row.path("todayCalls").asInt());
            assertEquals(attempts - limit, row.path("todayLimited").asInt());

            Thread.sleep(1100);
            assertOk(checkWithToken(app, userToken));
        }
        Assumptions.assumeTrue(verified, "机器过慢，无法在同一秒窗口内完成断言");
    }

    @Test
    void theLimitIsAppliedPerAppId() throws Exception {
        App strict = createApp(1);
        App relaxed = createApp(100);

        boolean verified = false;
        for (int round = 0; round < 4 && !verified; round++) {
            clearAppCounters(strict);
            clearAppCounters(relaxed);
            alignToSecondStart();
            long window = System.currentTimeMillis() / 1000;
            Resp first = checkWithToken(strict, userToken);
            Resp second = checkWithToken(strict, userToken);
            Resp other = checkWithToken(relaxed, userToken);
            Resp otherAgain = checkWithToken(relaxed, userToken);
            if (System.currentTimeMillis() / 1000 != window) {
                continue;
            }
            verified = true;
            assertOk(first);
            assertFail(second, 429, "A03003");
            assertOk(other);
            assertOk(otherAgain);
        }
        Assumptions.assumeTrue(verified, "机器过慢，无法在同一秒窗口内完成断言");
    }

    @Test
    void rejectedCredentialsDoNotConsumeAnyAppQuota() throws Exception {
        App app = createApp(2);
        boolean verified = false;
        for (int round = 0; round < 4 && !verified; round++) {
            clearAppCounters(app);
            alignToSecondStart();
            long window = System.currentTimeMillis() / 1000;
            for (int i = 0; i < 6; i++) {
                assertFail(check(app.appId, "wrong-secret-" + i, userToken), 401, "A03001");
            }
            Resp first = checkWithToken(app, userToken);
            Resp second = checkWithToken(app, userToken);
            if (System.currentTimeMillis() / 1000 != window) {
                continue;
            }
            verified = true;
            assertOk(first);
            assertOk(second);
        }
        Assumptions.assumeTrue(verified, "机器过慢，无法在同一秒窗口内完成断言");
    }

    // ---------------------------------------------------------------- 管理接口

    @Test
    void appManagementValidatesInputAndRejectsDuplicates() {
        App app = createApp(100);

        Map<String, Object> duplicate = new HashMap<>();
        duplicate.put("appName", app.name);
        duplicate.put("qpsLimit", 10);
        assertFail(post("admin", "/api/system/app", duplicate), 200, "B07001");

        for (int bad : new int[]{0, -1, 100001}) {
            Map<String, Object> body = new HashMap<>();
            body.put("appName", nextName());
            body.put("qpsLimit", bad);
            assertFail(post("admin", "/api/system/app", body), 200, "C01003");
        }
        Map<String, Object> blank = new HashMap<>();
        blank.put("appName", "  ");
        assertFail(post("admin", "/api/system/app", blank), 200, "C01003");

        Map<String, Object> missing = editBody(app, "0");
        missing.put("id", 987654321L);
        assertFail(put("admin", "/api/system/app", missing), 200, "B07002");
        assertFail(delete("admin", "/api/system/app/987654321"), 200, "B07002");
        assertFail(put("admin", "/api/system/app/987654321/secret", null), 200, "B07002");
    }

    @Test
    void appManagementIsClosedToOperatorsWithoutTheAppPermissions() {
        App app = createApp(100);
        for (String operator : new String[]{IT_DEPT, IT_ALL}) {
            assertFail(get(operator, "/api/system/app"), 403, "A01003");
            assertFail(get(operator, "/api/system/app/" + app.id + "/stats"), 403, "A01003");
            assertFail(post(operator, "/api/system/app", Collections.singletonMap("appName", "it-denied")), 403, "A01003");
            assertFail(put(operator, "/api/system/app/" + app.id + "/secret", null), 403, "A01003");
            assertFail(delete(operator, "/api/system/app/" + app.id), 403, "A01003");
        }
        assertEquals(Integer.valueOf(0), jdbc.queryForObject("SELECT COUNT(*) FROM sys_app WHERE app_name = 'it-denied'", Integer.class));
    }

    // ---------------------------------------------------------------- helpers

    private static final class App {
        final long id;
        final String appId;
        final String secret;
        final String name;
        final int qps;

        App(long id, String appId, String secret, String name, int qps) {
            this.id = id;
            this.appId = appId;
            this.secret = secret;
            this.name = name;
            this.qps = qps;
        }
    }

    private static String nextName() {
        return "it-" + System.nanoTime() + "-" + SEQ.incrementAndGet();
    }

    private App createApp(int qps) {
        String name = nextName();
        Map<String, Object> body = new HashMap<>();
        body.put("appName", name);
        body.put("qpsLimit", qps);
        body.put("owner", "it");
        Resp resp = post("admin", "/api/system/app", body);
        assertOk(resp);
        JsonNode data = resp.data();
        assertTrue(data.path("appId").asText().startsWith("app_"), resp.toString());
        assertNotNull(data.path("appSecret").asText());
        return new App(data.path("id").asLong(), data.path("appId").asText(), data.path("appSecret").asText(), name, qps);
    }

    private Map<String, Object> editBody(App app, String status) {
        Map<String, Object> body = new HashMap<>();
        body.put("id", app.id);
        body.put("appName", app.name);
        body.put("qpsLimit", app.qps);
        body.put("status", status);
        body.put("version", jdbc.queryForObject("SELECT version FROM sys_app WHERE id = ?", Integer.class, app.id));
        return body;
    }

    private void setStatus(App app, String status) {
        assertOk(put("admin", "/api/system/app", editBody(app, status)));
    }

    private String hashOf(App app) {
        return jdbc.queryForObject("SELECT secret_hash FROM sys_app WHERE id = ?", String.class, app.id);
    }

    private Resp check(String appId, String secret) {
        return check(appId, secret, userToken);
    }

    private Resp check(String appId, String secret, String token) {
        Map<String, String> headers = new HashMap<>();
        if (appId != null) {
            headers.put("X-App-Id", appId);
        }
        if (secret != null) {
            headers.put("X-App-Secret", secret);
        }
        return callWithHeaders(HttpMethod.GET, "/api/auth/check", token, headers);
    }

    private Resp checkWithToken(App app, String token) {
        return check(app.appId, app.secret, token);
    }

    private void clearAppCounters(App app) {
        Set<String> keys = redis.keys("app:rate:" + app.appId + ":*");
        if (keys != null && !keys.isEmpty()) {
            redis.delete(keys);
        }
        Set<String> stats = redis.keys("app:stat:" + app.appId + ":*");
        if (stats != null && !stats.isEmpty()) {
            redis.delete(stats);
        }
    }

    /**
     * 固定窗口按整秒计数，把请求对齐到秒初，保证一批请求落在同一个窗口里。
     */
    private static void alignToSecondStart() throws InterruptedException {
        long now = System.currentTimeMillis();
        long wait = 1000 - now % 1000;
        if (wait < 1000) {
            Thread.sleep(wait + 5);
        }
    }
}
