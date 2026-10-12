package com.company.permit.security;

import com.company.permit.framework.security.PasswordCipher;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

public class PasswordCipherTest {

    @Test
    public void resolve_解密成功_使用明文() {
        assertEquals("Admin@123456", PasswordCipher.resolve("cipher", "Admin@123456", false));
    }

    @Test
    public void resolve_开发环境允许明文回退() {
        assertEquals("Admin@123456", PasswordCipher.resolve("Admin@123456", null, true));
    }

    @Test
    public void resolve_生产环境拒绝明文回退() {
        assertNull(PasswordCipher.resolve("Admin@123456", null, false));
    }
}
