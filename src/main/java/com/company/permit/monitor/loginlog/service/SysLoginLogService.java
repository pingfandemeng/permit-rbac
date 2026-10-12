package com.company.permit.monitor.loginlog.service;

import com.company.permit.framework.web.PageResult;
import com.company.permit.monitor.loginlog.dto.LoginLogQueryDTO;
import com.company.permit.monitor.loginlog.excel.LoginLogExcel;
import com.company.permit.monitor.loginlog.vo.LoginLogVO;

import java.util.List;

public interface SysLoginLogService {
    PageResult<LoginLogVO> page(LoginLogQueryDTO query);

    List<LoginLogExcel> listForExport(LoginLogQueryDTO query);

    void clean();
}
