package com.company.permit.system.role.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

@Data
public class RoleCreateDTO {
    @NotBlank(message = "角色名称不能为空")
    @Size(max = 50)
    private String roleName;
    @NotBlank(message = "角色编码不能为空")
    @Size(max = 100)
    private String roleKey;
    @Pattern(regexp = "[1-5]", message = "数据范围只能为 1-5")
    private String dataScope;
    @Pattern(regexp = "[01]", message = "部门管理员标记只能为 0 或 1")
    private String deptAdminFlag;
    private Integer sort;
    @Pattern(regexp = "[01]", message = "状态只能为 0 或 1")
    private String status;
    @Size(max = 500)
    private String remark;
}
