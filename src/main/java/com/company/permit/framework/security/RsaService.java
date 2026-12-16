package com.company.permit.framework.security;

import cn.hutool.crypto.asymmetric.KeyType;
import cn.hutool.crypto.asymmetric.RSA;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

@Slf4j
@Service
public class RsaService {

    private final RSA rsa;

    public RsaService(SecurityProperties properties, Environment environment) {
        String privateKey = normalize(properties.getRsaPrivateKey());
        String publicKey = normalize(properties.getRsaPublicKey());
        if (StringUtils.hasText(privateKey)) {
            this.rsa = buildRsa(privateKey, publicKey);
            log.info("已加载配置的 RSA 密钥，多实例登录可共用公钥");
            return;
        }
        if (StringUtils.hasText(publicKey)) {
            throw new IllegalStateException("已配置 RSA 公钥但缺少私钥，无法解密登录密码");
        }
        if (isProdProfile(environment)) {
            throw new IllegalStateException("生产环境必须配置 permit.security.rsa-private-key（支持 PEM/Base64）");
        }
        this.rsa = new RSA();
        log.warn("未配置固定 RSA 密钥，当前使用进程级临时密钥；多实例部署前必须配置 permit.security.rsa-private-key");
    }

    public String publicKeyPem() {
        return "-----BEGIN PUBLIC KEY-----\n" + rsa.getPublicKeyBase64() + "\n-----END PUBLIC KEY-----";
    }

    public String decryptPassword(String cipherText) {
        try {
            return rsa.decryptStr(cipherText, KeyType.PrivateKey);
        } catch (Exception e) {
            log.warn("RSA 解密失败");
            return null;
        }
    }

    private boolean isProdProfile(Environment environment) {
        for (String profile : environment.getActiveProfiles()) {
            if ("prod".equals(profile)) {
                return true;
            }
        }
        return false;
    }

    private RSA buildRsa(String privateKeyBase64, String publicKeyBase64) {
        try {
            KeyFactory keyFactory = KeyFactory.getInstance("RSA");
            PrivateKey privateKey = keyFactory.generatePrivate(
                    new PKCS8EncodedKeySpec(Base64.getDecoder().decode(privateKeyBase64)));
            PublicKey publicKey;
            if (StringUtils.hasText(publicKeyBase64)) {
                publicKey = keyFactory.generatePublic(
                        new X509EncodedKeySpec(Base64.getDecoder().decode(publicKeyBase64)));
            } else {
                publicKey = derivePublicKey(keyFactory, privateKey);
            }
            return new RSA(privateKey, publicKey);
        } catch (Exception e) {
            throw new IllegalStateException("RSA 密钥格式不正确，请使用 PKCS#8 私钥与 X.509 公钥的 PEM/Base64", e);
        }
    }

    private PublicKey derivePublicKey(KeyFactory keyFactory, PrivateKey privateKey) throws Exception {
        if (!(privateKey instanceof RSAPrivateCrtKey)) {
            throw new IllegalStateException("RSA 私钥不包含公钥指数，请同时配置 rsa-public-key");
        }
        RSAPrivateCrtKey crtKey = (RSAPrivateCrtKey) privateKey;
        return keyFactory.generatePublic(new RSAPublicKeySpec(crtKey.getModulus(), crtKey.getPublicExponent()));
    }

    private String normalize(String key) {
        if (!StringUtils.hasText(key)) {
            return "";
        }
        return key.trim()
                .replace("\\n", "\n")
                .replaceAll("-----BEGIN [^-]+-----", "")
                .replaceAll("-----END [^-]+-----", "")
                .replaceAll("\\s", "");
    }
}
