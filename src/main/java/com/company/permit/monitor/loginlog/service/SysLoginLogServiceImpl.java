package com.company.permit.monitor.loginlog.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.company.permit.framework.excel.ExportGuard;
import com.company.permit.framework.log.LogRetention;
import com.company.permit.framework.web.Constants;
import com.company.permit.framework.web.PageResult;
import com.company.permit.monitor.LogQueryTimes;
import com.company.permit.monitor.loginlog.dto.LoginLogQueryDTO;
import com.company.permit.monitor.loginlog.entity.SysLoginLog;
import com.company.permit.monitor.loginlog.excel.LoginLogExcel;
import com.company.permit.monitor.loginlog.mapper.SysLoginLogMapper;
import com.company.permit.monitor.loginlog.vo.LoginLogVO;
import com.company.permit.system.config.service.SysConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SysLoginLogServiceImpl implements SysLoginLogService {

    private final SysLoginLogMapper loginLogMapper;
    private final SysConfigService configService;

    @Override
    public PageResult<LoginLogVO> page(LoginLogQueryDTO query) {
        LambdaQueryWrapper<SysLoginLog> wrapper = wrapper(query);
        Page<SysLoginLog> page = loginLogMapper.selectPage(new Page<>(query.safePageNum(), query.safePageSize()), wrapper);
        List<LoginLogVO> rows = new ArrayList<>();
        for (SysLoginLog e : page.getRecords()) {
            LoginLogVO vo = new LoginLogVO();
            vo.setLoginId(e.getLoginId());
            vo.setUsername(e.getUsername());
            vo.setLoginIp(e.getLoginIp());
            vo.setBrowser(e.getBrowser());
            vo.setOs(e.getOs());
            vo.setStatus(e.getStatus());
            vo.setMsg(e.getMsg());
            vo.setLoginTime(e.getLoginTime());
            rows.add(vo);
        }
        return new PageResult<>(page.getTotal(), rows);
    }

    @Override
    public List<LoginLogExcel> listForExport(LoginLogQueryDTO query) {
        LambdaQueryWrapper<SysLoginLog> wrapper = wrapper(query);
        Long total = loginLogMapper.selectCount(wrapper);
        ExportGuard.assertWithinLimit(total == null ? 0 : total);
        List<LoginLogExcel> rows = new ArrayList<>();
        if (total == null || total == 0) {
            return rows;
        }
        for (SysLoginLog e : loginLogMapper.selectList(wrapper)) {
            LoginLogExcel row = new LoginLogExcel();
            row.setUsername(e.getUsername());
            row.setLoginIp(e.getLoginIp());
            row.setBrowser(e.getBrowser());
            row.setOs(e.getOs());
            row.setStatus("0".equals(e.getStatus()) ? "成功" : "失败");
            row.setMsg(e.getMsg());
            row.setLoginTime(LogQueryTimes.format(e.getLoginTime()));
            rows.add(row);
        }
        return rows;
    }

    @Override
    public void clean() {
        int days = retentionDays();
        loginLogMapper.delete(new LambdaQueryWrapper<SysLoginLog>()
                .lt(SysLoginLog::getLoginTime, LogRetention.expireBefore(LocalDateTime.now(), days)));
    }

    private int retentionDays() {
        int days = configService.getInt(Constants.CFG_LOG_DAYS, 180);
        return days < 1 ? 180 : days;
    }

    private LambdaQueryWrapper<SysLoginLog> wrapper(LoginLogQueryDTO query) {
        LambdaQueryWrapper<SysLoginLog> wrapper = new LambdaQueryWrapper<>();
        wrapper.like(StringUtils.hasText(query.getUsername()), SysLoginLog::getUsername, query.getUsername())
                .eq(StringUtils.hasText(query.getStatus()), SysLoginLog::getStatus, query.getStatus())
                .ge(StringUtils.hasText(query.getBeginTime()), SysLoginLog::getLoginTime, LogQueryTimes.start(query.getBeginTime()))
                .le(StringUtils.hasText(query.getEndTime()), SysLoginLog::getLoginTime, LogQueryTimes.end(query.getEndTime()))
                .orderByDesc(SysLoginLog::getLoginId);
        return wrapper;
    }
}
