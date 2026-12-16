package com.company.permit.system.user.dto;

import lombok.Data;

import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.Size;
import java.util.List;

@Data
public class BatchRolesDTO {
    @NotEmpty(message = "用户ID不能为空")
    @Size(max = 200, message = "一次最多操作 200 个用户")
    private List<Long> userIds;
    @NotEmpty(message = "角色ID不能为空")
    @Size(max = 50, message = "一次最多分配 50 个角色")
    private List<Long> roleIds;
}
