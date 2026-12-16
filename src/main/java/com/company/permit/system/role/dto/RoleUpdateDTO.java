package com.company.permit.system.role.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

@Data
public class RoleUpdateDTO {
    @NotNull
    private Long roleId;
    @NotBlank
    @Size(max = 50)
    private String roleName;
    @Pattern(regexp = "[1-5]", message = "数据范围只能为 1-5")
    private String dataScope;
    @Pattern(regexp = "[01]", message = "部门管理员标记只能为 0 或 1")
    private String deptAdminFlag;
    private Integer sort;
    @Pattern(regexp = "[01]", message = "状态只能为 0 或 1")
    private String status;
    @NotNull
    private Integer version;
    @Size(max = 500)
    private String remark;
}
