package com.company.permit.system.menu.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

@Data
public class MenuSaveDTO {
    private Long menuId;
    private Long parentId;
    @NotBlank(message = "菜单名称不能为空")
    @Size(max = 50)
    private String menuName;
    @NotBlank(message = "菜单类型不能为空")
    @Pattern(regexp = "[MCF]", message = "菜单类型只能为 M、C 或 F")
    private String menuType;
    @Size(max = 200)
    private String path;
    @Size(max = 255)
    private String component;
    @Size(max = 100)
    private String perms;
    private Integer orderNum;
    @Pattern(regexp = "[01]", message = "显示状态只能为 0 或 1")
    private String visible;
    @Size(max = 100)
    private String icon;
    private Integer version;
    @Size(max = 500)
    private String remark;
}
