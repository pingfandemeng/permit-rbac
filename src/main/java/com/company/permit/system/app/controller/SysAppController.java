package com.company.permit.system.app.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import cn.dev33.satoken.annotation.SaCheckPermission;
import com.company.permit.framework.log.Log;
import com.company.permit.framework.log.OperType;
import com.company.permit.framework.security.RepeatSubmit;
import com.company.permit.framework.web.PageResult;
import com.company.permit.framework.web.R;
import com.company.permit.system.app.dto.AppCreateDTO;
import com.company.permit.system.app.dto.AppQueryDTO;
import com.company.permit.system.app.dto.AppUpdateDTO;
import com.company.permit.system.app.service.SysAppService;
import com.company.permit.system.app.vo.AppSecretVO;
import com.company.permit.system.app.vo.AppStatVO;
import com.company.permit.system.app.vo.AppVO;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "接入方管理")
@RestController
@RequestMapping("/api/system/app")
@RequiredArgsConstructor
@Validated
public class SysAppController {

    private final SysAppService appService;

    @GetMapping
    @SaCheckPermission("system:app:list")
    public R<PageResult<AppVO>> page(AppQueryDTO query) {
        return R.ok(appService.selectAppPage(query));
    }

    @GetMapping("/{id}/stats")
    @SaCheckPermission("system:app:query")
    public R<List<AppStatVO>> stats(@PathVariable Long id, @RequestParam(defaultValue = "7") int days) {
        return R.ok(appService.recentStats(id, days));
    }

    @PostMapping
    @SaCheckPermission("system:app:add")
    @Log(title = "接入方管理", operType = OperType.INSERT)
    @RepeatSubmit
    public R<AppSecretVO> add(@Validated @RequestBody AppCreateDTO dto) {
        return R.ok(appService.createApp(dto));
    }

    @PutMapping
    @SaCheckPermission("system:app:edit")
    @Log(title = "接入方管理", operType = OperType.UPDATE)
    @RepeatSubmit
    public R<Void> edit(@Validated @RequestBody AppUpdateDTO dto) {
        appService.updateApp(dto);
        return R.ok();
    }

    @PutMapping("/{id}/secret")
    @SaCheckPermission("system:app:resetSecret")
    @Log(title = "重置接入密钥", operType = OperType.UPDATE)
    @RepeatSubmit
    public R<AppSecretVO> resetSecret(@PathVariable Long id) {
        return R.ok(appService.resetSecret(id));
    }

    @DeleteMapping("/{id}")
    @SaCheckPermission("system:app:remove")
    @Log(title = "接入方管理", operType = OperType.DELETE)
    @RepeatSubmit
    public R<Void> remove(@PathVariable Long id) {
        appService.removeApp(id);
        return R.ok();
    }
}
