package com.company.permit.framework.config;

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.router.SaRouter;
import cn.dev33.satoken.stp.StpUtil;
import com.company.permit.framework.dataperm.DataScopeInterceptor;
import com.company.permit.framework.sa.PwdResetInterceptor;
import com.company.permit.system.app.interceptor.AppCheckInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.web.WebProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.CorsRegistration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;
import java.util.concurrent.TimeUnit;

@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final DataScopeInterceptor dataScopeInterceptor;
    private final PwdResetInterceptor pwdResetInterceptor;
    private final AppCheckInterceptor appCheckInterceptor;
    private final WebProperties webProperties;

    /**
     * 允许跨域的来源（支持通配），逗号分隔；留空表示仅同源（前端由本服务或同域 Nginx 托管时推荐）。
     */
    @Value("${permit.cors.allowed-origin-patterns:*}")
    private List<String> corsOriginPatterns;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(appCheckInterceptor)
                .addPathPatterns("/api/auth/check");
        registry.addInterceptor(new SaInterceptor(handle -> SaRouter
                        .match("/api/**")
                        .notMatch("/api/auth/login", "/api/auth/captcha")
                        .check(r -> StpUtil.checkLogin())))
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/auth/login", "/api/auth/captcha", "/actuator/**");
        registry.addInterceptor(pwdResetInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/auth/login", "/api/auth/captcha", "/api/auth/logout",
                        "/api/system/profile/password", "/actuator/**");
        registry.addInterceptor(dataScopeInterceptor)
                .addPathPatterns("/api/**");
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        if (corsOriginPatterns == null || corsOriginPatterns.isEmpty()) {
            return;
        }
        CorsRegistration registration = registry.addMapping("/api/**");
        registration.allowedOriginPatterns(corsOriginPatterns.toArray(new String[0]))
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .exposedHeaders("X-Trace-Id", "Authorization", "Retry-After")
                .allowCredentials(true)
                .maxAge(3600);
    }

    /**
     * 单体部署时托管 jar 内的前端：带 hash 的 /assets 长缓存，其余路径回落 index.html（Vue Router history 模式）。
     */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/assets/**")
                .addResourceLocations("classpath:/static/assets/")
                .setCacheControl(CacheControl.maxAge(365, TimeUnit.DAYS).cachePublic());
        registry.addResourceHandler("/**")
                .addResourceLocations(webProperties.getResources().getStaticLocations())
                .setCacheControl(CacheControl.noCache())
                .resourceChain(true)
                .addResolver(new SpaFallbackResolver());
    }
}
