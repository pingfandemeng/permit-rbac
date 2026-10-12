package com.company.permit.monitor.server.service;

import com.company.permit.monitor.server.vo.ServerInfoVO;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.lang.management.ManagementFactory;
import java.sql.Connection;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

@Service
@RequiredArgsConstructor
public class ServerInfoService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneId.of("Asia/Shanghai"));

    private final DataSource dataSource;
    private final StringRedisTemplate stringRedisTemplate;

    @Value("${spring.application.name:permit}")
    private String appName;

    @Value("${permit.app.version:1.0.0}")
    private String version;

    public ServerInfoVO info() {
        ServerInfoVO vo = new ServerInfoVO();
        vo.setAppName(appName);
        vo.setVersion(version);
        long start = ManagementFactory.getRuntimeMXBean().getStartTime();
        long uptime = ManagementFactory.getRuntimeMXBean().getUptime();
        vo.setStartTime(FMT.format(Instant.ofEpochMilli(start)));
        vo.setUptime(formatUptime(uptime));
        probeMysql(vo);
        probeRedis(vo);
        return vo;
    }

    private void probeMysql(ServerInfoVO vo) {
        try (Connection connection = dataSource.getConnection()) {
            if (connection.isValid(2)) {
                vo.setMysqlStatus("UP");
                vo.setMysqlMessage("连接正常");
            } else {
                vo.setMysqlStatus("DOWN");
                vo.setMysqlMessage("连接校验未通过");
            }
        } catch (Exception e) {
            vo.setMysqlStatus("DOWN");
            vo.setMysqlMessage("无法连接数据库");
        }
    }

    private void probeRedis(ServerInfoVO vo) {
        RedisConnection connection = null;
        try {
            connection = stringRedisTemplate.getConnectionFactory().getConnection();
            String pong = connection.ping();
            if (pong != null) {
                vo.setRedisStatus("UP");
                vo.setRedisMessage("连接正常");
            } else {
                vo.setRedisStatus("DOWN");
                vo.setRedisMessage("无响应");
            }
        } catch (Exception e) {
            vo.setRedisStatus("DOWN");
            vo.setRedisMessage("无法连接 Redis");
        } finally {
            if (connection != null) {
                try {
                    connection.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private String formatUptime(long millis) {
        long seconds = millis / 1000;
        long days = seconds / 86400;
        long hours = (seconds % 86400) / 3600;
        long minutes = (seconds % 3600) / 60;
        return days + " 天 " + hours + " 小时 " + minutes + " 分";
    }
}
