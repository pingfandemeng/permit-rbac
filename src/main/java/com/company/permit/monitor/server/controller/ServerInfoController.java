package com.company.permit.monitor.server.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import cn.dev33.satoken.annotation.SaCheckPermission;
import com.company.permit.framework.web.R;
import com.company.permit.monitor.server.service.ServerInfoService;
import com.company.permit.monitor.server.vo.ServerInfoVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "服务监控")
@RestController
@RequestMapping("/api/monitor/server")
@RequiredArgsConstructor
public class ServerInfoController {

    private final ServerInfoService serverInfoService;

    @GetMapping
    @SaCheckPermission("monitor:server:list")
    public R<ServerInfoVO> info() {
        return R.ok(serverInfoService.info());
    }
}
