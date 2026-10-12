package com.company.permit.framework.security;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "permit.security")
public class SecurityProperties {
    /**
     * 登录与改密在 RSA 解密失败时是否接受明文。生产环境必须为 false。
     */
    private boolean allowPlaintextPassword = false;

    /**
     * /api/auth/check 是否强制校验接入方 appId / appSecret 并按 appId 限流。
     */
    private boolean appCheckEnabled = true;
}
