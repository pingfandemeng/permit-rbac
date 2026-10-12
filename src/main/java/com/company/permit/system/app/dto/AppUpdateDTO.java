package com.company.permit.system.app.dto;

import lombok.Data;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

@Data
public class AppUpdateDTO {
    @NotNull(message = "主键不能为空")
    private Long id;
    @NotBlank(message = "接入方名称不能为空")
    @Size(max = 100, message = "接入方名称不能超过 100 字")
    private String appName;
    @NotNull(message = "QPS 上限不能为空")
    @Min(value = 1, message = "QPS 上限须在 1-100000 之间")
    @Max(value = 100000, message = "QPS 上限须在 1-100000 之间")
    private Integer qpsLimit;
    @Size(max = 100, message = "负责人不能超过 100 字")
    private String owner;
    @Pattern(regexp = "[01]", message = "状态只能为 0 或 1")
    private String status;
    @Size(max = 500, message = "备注不能超过 500 字")
    private String remark;
    private Integer version;
}
