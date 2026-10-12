package com.company.permit.system.app.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class AppVO {
    private Long id;
    private String appId;
    private String appName;
    private String secretHint;
    private Integer qpsLimit;
    private String owner;
    private String status;
    private Integer version;
    private String remark;
    private LocalDateTime createTime;
    private long todayCalls;
    private long todayLimited;
}
