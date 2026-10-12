package com.company.permit.system.user.excel;

import com.alibaba.excel.annotation.ExcelIgnore;
import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

@Data
public class UserImportRow {
    @ExcelProperty("用户名")
    private String username;
    @ExcelProperty("姓名")
    private String nickname;
    @ExcelProperty("手机号")
    private String phone;
    @ExcelProperty("邮箱")
    private String email;
    @ExcelProperty("部门编码")
    private String deptKey;
    @ExcelProperty("角色编码")
    private String roleKeys;
    @ExcelIgnore
    private Integer excelRow;
}
