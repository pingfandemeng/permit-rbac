package com.company.permit.system.app.dto;

import com.company.permit.framework.web.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class AppQueryDTO extends PageQuery {
    private String appName;
    private String appId;
    private String status;
}
