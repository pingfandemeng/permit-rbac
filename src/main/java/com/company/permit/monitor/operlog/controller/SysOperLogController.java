package com.company.permit.monitor.operlog.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import cn.dev33.satoken.annotation.SaCheckPermission;
import com.company.permit.framework.excel.ExcelExportHelper;
import com.company.permit.framework.log.Log;
import com.company.permit.framework.log.OperType;
import com.company.permit.framework.web.PageResult;
import com.company.permit.framework.web.R;
import com.company.permit.monitor.operlog.dto.OperLogQueryDTO;
import com.company.permit.monitor.operlog.excel.OperLogExcel;
import com.company.permit.monitor.operlog.service.SysOperLogService;
import com.company.permit.monitor.operlog.vo.OperLogVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

@Tag(name = "操作日志")
@RestController
@RequestMapping("/api/monitor/operlog")
@RequiredArgsConstructor
public class SysOperLogController {

    private final SysOperLogService operLogService;

    @GetMapping
    @SaCheckPermission("monitor:operlog:list")
    public R<PageResult<OperLogVO>> page(OperLogQueryDTO query) {
        return R.ok(operLogService.page(query));
    }

    @GetMapping("/export")
    @SaCheckPermission("monitor:operlog:export")
    @Log(title = "操作日志", operType = OperType.EXPORT)
    public void export(OperLogQueryDTO query, HttpServletResponse response) throws IOException {
        ExcelExportHelper.write(response, "操作日志", "操作日志", OperLogExcel.class, operLogService.listForExport(query));
    }

    @DeleteMapping
    @SaCheckPermission("monitor:operlog:remove")
    @Log(title = "操作日志", operType = OperType.DELETE)
    public R<Void> clean() {
        operLogService.clean();
        return R.ok();
    }
}
