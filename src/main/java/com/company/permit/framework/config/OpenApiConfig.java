package com.company.permit.framework.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    private static final String SCHEME = "Authorization";

    @Bean
    public OpenAPI permitOpenApi(@Value("${permit.app.version:1.0.0}") String version) {
        return new OpenAPI()
                .info(new Info()
                        .title("权限管理平台 API")
                        .version(version)
                        .description("统一响应 {code,msg,data,traceId}；业务码见 docs/dev-plan.md 附录 C。"
                                + "登录后在右上角“Authorize”填入 Token（无需手写 Bearer 前缀）；"
                                + "/api/auth/check 另需请求头 X-App-Id / X-App-Secret。"))
                .components(new Components().addSecuritySchemes(SCHEME, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .description("登录接口返回的 token")))
                .addSecurityItem(new SecurityRequirement().addList(SCHEME));
    }
}
