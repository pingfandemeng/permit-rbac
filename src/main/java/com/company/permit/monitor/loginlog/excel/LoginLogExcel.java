package com.company.permit.monitor.loginlog.excel;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

@Data
public class LoginLogExcel {
    @ExcelProperty("账号")
    private String username;
    @ExcelProperty("IP")
    private String loginIp;
    @ExcelProperty("浏览器")
    private String browser;
    @ExcelProperty("操作系统")
    private String os;
    @ExcelProperty("结果")
    private String status;
    @ExcelProperty("说明")
    private String msg;
    @ExcelProperty("时间")
    private String loginTime;
}
