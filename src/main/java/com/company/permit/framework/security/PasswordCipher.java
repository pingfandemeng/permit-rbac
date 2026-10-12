package com.company.permit.framework.security;

public final class PasswordCipher {
    private PasswordCipher() {
    }

    /**
     * @param decrypted RSA 解密结果，失败时为 null
     * @param allowPlaintext 仅开发环境允许把原文当作密码
     * @return 可用明文；生产环境解密失败时返回 null
     */
    public static String resolve(String raw, String decrypted, boolean allowPlaintext) {
        if (decrypted != null) {
            return decrypted;
        }
        if (allowPlaintext && raw != null && !raw.isEmpty()) {
            return raw;
        }
        return null;
    }
}
