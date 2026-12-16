package com.company.permit.system.role.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import java.util.List;

@Data
public class RoleDataScopeDTO {
    @NotBlank
    @Pattern(regexp = "[1-5]", message = "数据范围只能为 1-5")
    private String dataScope;
    @Size(max = 500, message = "自定义数据范围最多选择 500 个部门")
    private List<Long> deptIds;
}
