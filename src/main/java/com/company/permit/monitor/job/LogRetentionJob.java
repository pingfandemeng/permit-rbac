package com.company.permit.monitor.job;

import com.company.permit.monitor.loginlog.service.SysLoginLogService;
import com.company.permit.monitor.operlog.service.SysOperLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class LogRetentionJob {

    private final SysLoginLogService loginLogService;
    private final SysOperLogService operLogService;

    @Scheduled(cron = "0 30 2 * * ?")
    public void cleanExpiredLogs() {
        loginLogService.clean();
        operLogService.clean();
        log.info("已按保留天数清理登录日志与操作日志");
    }
}
