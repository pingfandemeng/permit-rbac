package com.company.permit.system.user.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import java.util.List;

@Data
public class BatchStatusDTO {
    @NotEmpty(message = "用户ID不能为空")
    @Size(max = 200, message = "一次最多操作 200 个用户")
    private List<Long> userIds;
    @NotBlank(message = "状态不能为空")
    @Pattern(regexp = "[01]", message = "状态只能为 0 或 1")
    private String status;
}
