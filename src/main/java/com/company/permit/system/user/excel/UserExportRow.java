package com.company.permit.system.user.excel;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

@Data
public class UserExportRow {
    @ExcelProperty("用户名")
    private String username;
    @ExcelProperty("姓名")
    private String nickname;
    @ExcelProperty("部门")
    private String deptName;
    @ExcelProperty("手机号")
    private String phone;
    @ExcelProperty("状态")
    private String status;
    @ExcelProperty("创建时间")
    private String createTime;
}
