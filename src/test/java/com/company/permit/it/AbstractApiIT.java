package com.company.permit.it;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.company.permit.framework.cache.CacheKeys;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 集成测试基类：连接本机 MySQL（permit_test）与 Redis（db 1），通过 MockMvc 走完整的拦截器、鉴权与数据权限链路。
 * 运行：mvn verify（需先启动 MySQL / Redis 并创建 permit_test 库，见 README）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public abstract class AbstractApiIT {

    protected static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected StringRedisTemplate redis;
    @Autowired
    protected JdbcTemplate jdbc;

    private final Map<String, String> tokens = new HashMap<>();

    @BeforeAll
    void resetFixtures() {
        ItFixtures.reset(jdbc, redis);
        tokens.clear();
    }

    protected static final class Resp {
        public final int status;
        public final JsonNode body;
        public final MvcResult raw;

        Resp(int status, JsonNode body, MvcResult raw) {
            this.status = status;
            this.body = body;
            this.raw = raw;
        }

        public String code() {
            return body.path("code").asText();
        }

        public JsonNode data() {
            return body.path("data");
        }

        public String header(String name) {
            return raw.getResponse().getHeader(name);
        }

        @Override
        public String toString() {
            return "HTTP " + status + " " + body;
        }
    }

    protected String tokenOf(String username) {
        String cached = tokens.get(username);
        if (cached != null) {
            return cached;
        }
        String token = login(username, ItFixtures.PASSWORD);
        tokens.put(username, token);
        return token;
    }

    protected String login(String username, String password) {
        ItFixtures.clearLoginGuards(redis);
        Resp resp = attemptLogin(username, password, null);
        assertEquals("200", resp.code(), "登录失败 " + username + ": " + resp);
        return resp.data().path("token").asText();
    }

    /**
     * 走真实的验证码与登录接口，不清理限流/重试计数，用于测试登录失败路径。
     *
     * @param captchaOverride 为 null 时使用 Redis 中的真实验证码
     */
    protected Resp attemptLogin(String username, String password, String captchaOverride) {
        try {
            JsonNode captcha = JSON.readTree(mvc.perform(MockMvcRequestBuilders.get("/api/auth/captcha"))
                    .andReturn().getResponse().getContentAsString()).path("data");
            String key = captcha.path("captchaKey").asText();
            String code = captchaOverride != null ? captchaOverride : redis.opsForValue().get(CacheKeys.captcha(key));
            return loginWithCaptcha(username, password, key, code);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    protected Resp loginWithCaptcha(String username, String password, String captchaKey, String captchaCode) {
        try {
            ObjectNode body = JSON.createObjectNode();
            body.put("username", username);
            body.put("password", password);
            body.put("captchaCode", captchaCode);
            body.put("captchaKey", captchaKey);
            return toResp(mvc.perform(MockMvcRequestBuilders.post("/api/auth/login")
                    .contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsBytes(body))).andReturn());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    protected String newCaptchaKey() {
        try {
            JsonNode captcha = JSON.readTree(mvc.perform(MockMvcRequestBuilders.get("/api/auth/captcha"))
                    .andReturn().getResponse().getContentAsString()).path("data");
            return captcha.path("captchaKey").asText();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    protected String captchaAnswer(String captchaKey) {
        return redis.opsForValue().get(CacheKeys.captcha(captchaKey));
    }

    protected Resp get(String user, String uri) {
        return call(HttpMethod.GET, uri, user, null);
    }

    protected Resp post(String user, String uri, Object body) {
        return call(HttpMethod.POST, uri, user, body);
    }

    protected Resp put(String user, String uri, Object body) {
        return call(HttpMethod.PUT, uri, user, body);
    }

    protected Resp delete(String user, String uri) {
        return call(HttpMethod.DELETE, uri, user, null);
    }

    /**
     * @param user 用户名；null 表示匿名
     */
    protected Resp call(HttpMethod method, String uri, String user, Object body) {
        String token = user == null ? null : tokenOf(user);
        return callWithToken(method, uri, token, body);
    }

    protected Resp callWithToken(HttpMethod method, String uri, String token, Object body) {
        clearRepeatGuard();
        try {
            MockHttpServletRequestBuilder builder = MockMvcRequestBuilders.request(method, uri);
            if (token != null) {
                builder.header("Authorization", "Bearer " + token);
            }
            if (body != null) {
                builder.contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsBytes(body));
            }
            return toResp(mvc.perform(builder).andReturn());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    protected Resp callRaw(HttpMethod method, String uri, String user, String contentType, String rawBody) {
        clearRepeatGuard();
        try {
            MockHttpServletRequestBuilder builder = MockMvcRequestBuilders.request(method, uri)
                    .header("Authorization", "Bearer " + tokenOf(user))
                    .contentType(contentType).content(rawBody);
            return toResp(mvc.perform(builder).andReturn());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    protected Resp callWithHeaders(HttpMethod method, String uri, String token, Map<String, String> headers) {
        clearRepeatGuard();
        try {
            MockHttpServletRequestBuilder builder = MockMvcRequestBuilders.request(method, uri);
            if (token != null) {
                builder.header("Authorization", "Bearer " + token);
            }
            headers.forEach(builder::header);
            return toResp(mvc.perform(builder).andReturn());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    protected Resp upload(String user, String uri, byte[] content) {
        clearRepeatGuard();
        try {
            MockMultipartFile file = new MockMultipartFile("file", "users.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", content);
            MockHttpServletRequestBuilder builder = MockMvcRequestBuilders.multipart(uri).file(file)
                    .header("Authorization", "Bearer " + tokenOf(user));
            return toResp(mvc.perform(builder).andReturn());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    protected byte[] download(String user, String uri) {
        clearRepeatGuard();
        try {
            MvcResult result = mvc.perform(MockMvcRequestBuilders.get(uri)
                    .header("Authorization", "Bearer " + tokenOf(user))).andReturn();
            assertEquals(200, result.getResponse().getStatus(), "下载失败 " + uri);
            return result.getResponse().getContentAsByteArray();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    protected Resp toResp(MvcResult result) throws Exception {
        String text = result.getResponse().getContentAsString();
        JsonNode json = text == null || text.isEmpty() ? JSON.createObjectNode() : JSON.readTree(text);
        return new Resp(result.getResponse().getStatus(), json, result);
    }

    protected void clearRepeatGuard() {
        Set<String> keys = redis.keys("repeat:*");
        if (keys != null && !keys.isEmpty()) {
            redis.delete(keys);
        }
    }

    protected static void assertOk(Resp resp) {
        assertEquals(200, resp.status, resp.toString());
        assertEquals("200", resp.code(), resp.toString());
    }

    protected static void assertFail(Resp resp, int httpStatus, String code) {
        assertEquals(httpStatus, resp.status, resp.toString());
        assertEquals(code, resp.code(), resp.toString());
    }

    protected Set<String> visibleFixtureUsers(String operator) {
        return visibleFixtureUsers(operator, "");
    }

    protected Set<String> visibleFixtureUsers(String operator, String query) {
        Resp resp = get(operator, "/api/system/user?pageNum=1&pageSize=100" + query);
        assertOk(resp);
        List<String> names = new ArrayList<>();
        for (JsonNode row : resp.data().path("rows")) {
            String name = row.path("username").asText();
            if (ItFixtures.fixtureUsernames().contains(name)) {
                names.add(name);
            }
        }
        return new TreeSet<>(names);
    }

    protected static Set<String> names(String... names) {
        Set<String> set = new TreeSet<>();
        for (String n : names) {
            set.add(n);
        }
        return set;
    }

    protected Map<String, Object> userBody(String username, long deptId, int version) {
        Map<String, Object> body = new HashMap<>();
        body.put("userId", ItFixtures.id(username));
        body.put("nickname", username + "-edited");
        body.put("deptId", deptId);
        body.put("version", version);
        return body;
    }

    protected int versionOf(String username) {
        Integer v = jdbc.queryForObject("SELECT version FROM sys_user WHERE user_id = ?", Integer.class, ItFixtures.id(username));
        return v == null ? 0 : v;
    }

    protected String passwordHashOf(long userId) {
        return jdbc.queryForObject("SELECT password FROM sys_user WHERE user_id = ?", String.class, userId);
    }
}
