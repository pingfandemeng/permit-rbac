package com.company.permit.system.app.interceptor;

import com.company.permit.framework.security.SecurityProperties;
import com.company.permit.framework.web.ErrorCode;
import com.company.permit.framework.web.ServiceException;
import com.company.permit.system.app.service.AppAccessService;
import com.company.permit.system.app.support.AppPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * 仅挂在 /api/auth/check：业务系统必须携带 X-App-Id / X-App-Secret，按 appId 限流，429 时附带 Retry-After。
 */
@Component
@RequiredArgsConstructor
public class AppCheckInterceptor implements HandlerInterceptor {

    public static final String HEADER_APP_ID = "X-App-Id";
    public static final String HEADER_APP_SECRET = "X-App-Secret";
    public static final String ATTR_APP_ID = "permit.appId";

    private final AppAccessService accessService;
    private final SecurityProperties securityProperties;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!securityProperties.isAppCheckEnabled() || HttpMethod.OPTIONS.matches(request.getMethod())) {
            return true;
        }
        AppPrincipal principal = accessService.authenticate(
                request.getHeader(HEADER_APP_ID), request.getHeader(HEADER_APP_SECRET));
        try {
            accessService.acquire(principal);
        } catch (ServiceException e) {
            if (e.getErrorCode() == ErrorCode.A03003) {
                response.setHeader("Retry-After", "1");
                response.setHeader("X-RateLimit-Limit", String.valueOf(principal.getQpsLimit()));
            }
            throw e;
        }
        request.setAttribute(ATTR_APP_ID, principal.getAppId());
        return true;
    }
}
