package com.company.permit.monitor.server.vo;

import lombok.Data;

@Data
public class ServerInfoVO {
    private String appName;
    private String version;
    private String startTime;
    private String uptime;
    private String mysqlStatus;
    private String mysqlMessage;
    private String redisStatus;
    private String redisMessage;
}
