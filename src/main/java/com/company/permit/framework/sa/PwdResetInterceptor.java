package com.company.permit.framework.sa;

import cn.dev33.satoken.stp.StpUtil;
import com.company.permit.framework.security.PasswordExpiry;
import com.company.permit.framework.web.Constants;
import com.company.permit.framework.web.ErrorCode;
import com.company.permit.framework.web.ServiceException;
import com.company.permit.system.config.service.SysConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * 需要先改密码的账号（首次登录、管理员重置、密码已过期）只能访问改密相关接口。
 * 过期按会话里的起算时间和当前配置逐次判断，长会话中途过期或调整有效期都会在下一次请求生效。
 */
@Component
@RequiredArgsConstructor
public class PwdResetInterceptor implements HandlerInterceptor {

    private static final Set<String> ALLOWED = new HashSet<>(Arrays.asList(
            "/api/auth/logout",
            "/api/auth/info",
            "/api/auth/check",
            "/api/system/profile",
            "/api/system/profile/password"
    ));

    private final SysConfigService configService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!StpUtil.isLogin()) {
            return true;
        }
        String uri = request.getRequestURI();
        if (ALLOWED.contains(uri) || uri.startsWith("/api/system/profile")) {
            return true;
        }
        if (!passwordChangeRequired()) {
            return true;
        }
        throw new ServiceException(ErrorCode.A01007);
    }

    private boolean passwordChangeRequired() {
        Object flag = StpUtil.getSession().get(Constants.SESSION_PWD_RESET_FLAG);
        if (Constants.FLAG_YES.equals(String.valueOf(flag))) {
            return true;
        }
        Object base = StpUtil.getSession().get(Constants.SESSION_PWD_BASE_MILLIS);
        long baseMillis = base instanceof Number ? ((Number) base).longValue() : 0L;
        if (baseMillis <= 0) {
            return false;
        }
        int expireDays = configService.getInt(Constants.CFG_PWD_EXPIRE_DAYS, Constants.DEFAULT_PWD_EXPIRE_DAYS);
        return PasswordExpiry.isExpiredAt(baseMillis, expireDays, LocalDateTime.now());
    }
}
