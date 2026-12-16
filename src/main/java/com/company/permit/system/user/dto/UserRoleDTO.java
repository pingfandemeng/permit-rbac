package com.company.permit.system.user.dto;

import lombok.Data;

import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.util.List;

@Data
public class UserRoleDTO {
    @NotNull
    private Long userId;
    @NotEmpty(message = "角色ID不能为空")
    @Size(max = 50, message = "一次最多分配 50 个角色")
    private List<Long> roleIds;
}
