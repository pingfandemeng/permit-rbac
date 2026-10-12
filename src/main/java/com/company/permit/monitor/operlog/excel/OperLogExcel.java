package com.company.permit.monitor.operlog.excel;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

@Data
public class OperLogExcel {
    @ExcelProperty("模块")
    private String title;
    @ExcelProperty("操作人")
    private String operName;
    @ExcelProperty("类型")
    private String operType;
    @ExcelProperty("方法")
    private String method;
    @ExcelProperty("请求参数")
    private String operParam;
    @ExcelProperty("IP")
    private String operIp;
    @ExcelProperty("结果")
    private String status;
    @ExcelProperty("耗时(ms)")
    private Long costTime;
    @ExcelProperty("时间")
    private String operTime;
}
