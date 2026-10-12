package com.company.permit.it;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static com.company.permit.it.ItFixtures.IT_DEPT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 接口约定：统一响应结构、链路 ID、未知接口、分页上限、校验失败不泄露堆栈。
 */
class ApiContractIT extends AbstractApiIT {

    @Test
    void unknownApiPathsReturn404ToLoggedInUsersAnd401ToAnonymous() {
        assertFail(get(IT_DEPT, "/api/does-not-exist"), 404, "C01005");
        assertFail(get(IT_DEPT, "/api/system/user/1/unknown/segments"), 404, "C01005");
        assertFail(post(IT_DEPT, "/api/system/nothing", Collections.singletonMap("a", "b")), 404, "C01005");

        assertFail(callWithToken(HttpMethod.GET, "/api/does-not-exist", null, null), 401, "A01001");
        assertFail(callWithToken(HttpMethod.POST, "/api/system/nothing", null, null), 401, "A01001");
    }

    @Test
    void everyResponseCarriesATraceIdThatMatchesTheHeader() {
        Resp ok = get(IT_DEPT, "/api/system/user?pageNum=1&pageSize=5");
        Resp forbidden = get(IT_DEPT, "/api/system/role");
        Resp unauthenticated = callWithToken(HttpMethod.GET, "/api/system/user", null, null);
        Resp invalid = post(IT_DEPT, "/api/system/user", Collections.singletonMap("username", ""));
        Resp missing = get(IT_DEPT, "/api/nope");

        for (Resp resp : new Resp[]{ok, forbidden, unauthenticated, invalid, missing}) {
            String traceId = resp.body.path("traceId").asText();
            assertFalse(traceId.isEmpty(), resp.toString());
            assertEquals(traceId, resp.header("X-Trace-Id"), resp.toString());
        }
    }

    @Test
    void aWellFormedClientTraceIdIsEchoedBack() {
        Map<String, String> headers = new HashMap<>();
        headers.put("X-Trace-Id", "it-trace-1234567890");
        Resp resp = callWithHeaders(HttpMethod.GET, "/api/auth/captcha", null, headers);
        assertEquals("it-trace-1234567890", resp.header("X-Trace-Id"));
        assertEquals("it-trace-1234567890", resp.body.path("traceId").asText());
    }

    @Test
    void malformedClientTraceIdsAreReplaced() {
        StringBuilder tooLong = new StringBuilder();
        for (int i = 0; i < 80; i++) {
            tooLong.append('a');
        }
        for (String bad : new String[]{"short", "has space in it", "inject\u0000null", "a/b/c/d/e/f/g/h", "<script>alert(1)</script>", tooLong.toString()}) {
            Map<String, String> headers = new HashMap<>();
            headers.put("X-Trace-Id", bad);
            Resp resp = callWithHeaders(HttpMethod.GET, "/api/auth/captcha", null, headers);
            String traceId = resp.header("X-Trace-Id");
            assertNotEquals(bad, traceId);
            assertTrue(traceId.matches("[A-Za-z0-9_-]{8,64}"), traceId);
        }
    }

    @Test
    void paginationParametersAreClampedInsteadOfFailing() {
        for (String query : new String[]{"pageNum=0&pageSize=0", "pageNum=-5&pageSize=-1", "pageNum=1&pageSize=100000",
                "pageNum=99999999&pageSize=10"}) {
            Resp resp = get(IT_DEPT, "/api/system/user?" + query);
            assertOk(resp);
            assertTrue(resp.data().path("rows").size() <= 100, resp.toString());
        }
    }

    @Test
    void validationFailuresDoNotLeakInternals() {
        Resp resp = post(IT_DEPT, "/api/system/user", Collections.singletonMap("username", ""));
        assertEquals("C01003", resp.code(), resp.toString());
        String raw = resp.body.toString();
        assertFalse(raw.contains("Exception"), raw);
        assertFalse(raw.contains("com.company"), raw);
        assertFalse(raw.contains("org.springframework"), raw);
    }

    @Test
    void aMalformedJsonBodyIsAClientErrorNotAServerError() {
        Resp resp = callRaw(HttpMethod.POST, "/api/system/user", IT_DEPT, "application/json", "{\"username\": ");
        assertFail(resp, 200, "C01003");
        assertFalse(resp.body.toString().contains("Exception"), resp.toString());
    }

    @Test
    void aWrongFieldTypeInTheBodyIsAClientError() {
        Resp resp = callRaw(HttpMethod.POST, "/api/system/user", IT_DEPT, "application/json",
                "{\"username\": \"x_type\", \"nickname\": \"x\", \"deptId\": \"not-a-number\"}");
        assertFail(resp, 200, "C01003");
    }

    @Test
    void anUnsupportedContentTypeIsAClientError() {
        Resp resp = callRaw(HttpMethod.POST, "/api/system/user", IT_DEPT, "text/plain", "username=x");
        assertEquals(415, resp.status, resp.toString());
        assertEquals("C01003", resp.code(), resp.toString());
    }

    @Test
    void aNonNumericPathVariableIsAClientError() {
        assertFail(get(IT_DEPT, "/api/system/user/not-a-number"), 200, "C01003");
        assertFail(get(IT_DEPT, "/api/system/dept/abc"), 200, "C01003");
        assertFail(delete(IT_DEPT, "/api/system/user/abc"), 200, "C01003");
    }

    @Test
    void aNonNumericQueryParameterIsAClientError() {
        assertFail(get(IT_DEPT, "/api/system/user?pageNum=abc"), 200, "C01003");
        assertFail(get(IT_DEPT, "/api/system/user?deptId=abc"), 200, "C01003");
    }

    @Test
    void aWrongTypeOnAnotherEndpointIsAClientError() {
        assertFail(get("admin", "/api/system/app/1/stats?days=abc"), 200, "C01003");
    }
}
