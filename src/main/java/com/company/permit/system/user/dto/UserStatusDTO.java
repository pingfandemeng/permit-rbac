package com.company.permit.system.user.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;

@Data
public class UserStatusDTO {
    @NotNull(message = "用户ID不能为空")
    private Long userId;
    @NotBlank(message = "状态不能为空")
    @Pattern(regexp = "[01]", message = "状态只能为 0 或 1")
    private String status;
}
