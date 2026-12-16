package com.company.permit.system.auth;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.company.permit.framework.web.R;
import com.company.permit.system.auth.dto.LoginDTO;
import com.company.permit.system.auth.service.AuthService;
import com.company.permit.system.auth.vo.AuthInfoVO;
import com.company.permit.system.auth.vo.CaptchaVO;
import com.company.permit.system.auth.vo.LoginVO;
import com.company.permit.system.auth.vo.PublicKeyVO;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;

@Tag(name = "认证登录")
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Validated
public class AuthController {

    private final AuthService authService;

    @Operation(summary = "获取图形验证码与登录用 RSA 公钥")
    @SecurityRequirements
    @GetMapping("/captcha")
    public R<CaptchaVO> captcha() {
        return R.ok(authService.createCaptcha());
    }

    @Operation(summary = "获取登录/改密用 RSA 公钥")
    @SecurityRequirements
    @GetMapping("/publicKey")
    public R<PublicKeyVO> publicKey() {
        return R.ok(authService.publicKey());
    }

    @Operation(summary = "账号登录", description = "password 为 RSA 公钥加密后的 Base64；验证码一次有效。")
    @SecurityRequirements
    @PostMapping("/login")
    public R<LoginVO> login(@Validated @RequestBody LoginDTO dto, HttpServletRequest request) {
        return R.ok(authService.login(dto, request));
    }

    @Operation(summary = "退出登录")
    @PostMapping("/logout")
    public R<Void> logout() {
        authService.logout();
        return R.ok();
    }

    @Operation(summary = "当前用户信息、权限标识与菜单路由")
    @GetMapping("/info")
    public R<AuthInfoVO> info() {
        return R.ok(authService.info());
    }

    @Operation(summary = "业务系统远程鉴权",
            description = "校验 Token 并返回用户信息与权限标识集合。按接入方 appId 限流，超限返回 HTTP 429（含 Retry-After）。")
    @Parameter(name = "X-App-Id", in = ParameterIn.HEADER, required = true, description = "接入方 appId")
    @Parameter(name = "X-App-Secret", in = ParameterIn.HEADER, required = true, description = "接入方 appSecret")
    @GetMapping("/check")
    public R<AuthInfoVO> check() {
        return R.ok(authService.check());
    }
}
