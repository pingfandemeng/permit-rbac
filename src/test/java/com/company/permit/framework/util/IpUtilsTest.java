package com.company.permit.framework.util;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IpUtilsTest {

    @Test
    void ipv6LoopbackIsNormalized() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("0:0:0:0:0:0:0:1");
        assertEquals("127.0.0.1", IpUtils.getIp(request));
        request.setRemoteAddr("::1");
        assertEquals("127.0.0.1", IpUtils.getIp(request));
    }

    @Test
    void forwardedForTakesPrecedenceAndUsesFirstHop() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "203.0.113.7, 10.0.0.2");
        assertEquals("203.0.113.7", IpUtils.getIp(request));
    }

    @Test
    void fallsBackToRealIpThenRemoteAddr() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "unknown");
        request.addHeader("X-Real-IP", "198.51.100.9");
        assertEquals("198.51.100.9", IpUtils.getIp(request));
        MockHttpServletRequest plain = new MockHttpServletRequest();
        plain.setRemoteAddr("10.0.0.1");
        assertEquals("10.0.0.1", IpUtils.getIp(plain));
    }
}
