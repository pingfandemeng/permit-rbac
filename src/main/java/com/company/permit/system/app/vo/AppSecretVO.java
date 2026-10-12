package com.company.permit.system.app.vo;

import lombok.Data;

@Data
public class AppSecretVO {
    private Long id;
    private String appId;
    /**
     * 明文仅在创建与重置时返回一次，库内只保存摘要。
     */
    private String appSecret;
}
