package com.company.permit.system.app.support;

import lombok.Value;

@Value
public class AppPrincipal {
    String appId;
    int qpsLimit;
}
