package com.company.permit.monitor.operlog.service;

import com.company.permit.framework.log.OperLogBO;
import com.company.permit.framework.log.OperLogWriter;
import com.company.permit.framework.web.PageResult;
import com.company.permit.monitor.operlog.dto.OperLogQueryDTO;
import com.company.permit.monitor.operlog.excel.OperLogExcel;
import com.company.permit.monitor.operlog.vo.OperLogVO;

import java.util.List;

public interface SysOperLogService extends OperLogWriter {
    PageResult<OperLogVO> page(OperLogQueryDTO query);

    List<OperLogExcel> listForExport(OperLogQueryDTO query);

    void clean();
}
