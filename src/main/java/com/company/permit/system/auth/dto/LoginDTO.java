package com.company.permit.system.auth.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

@Data
public class LoginDTO {
    @NotBlank(message = "用户名不能为空")
    @Size(max = 50, message = "用户名不能超过 50 个字符")
    private String username;
    @NotBlank(message = "密码不能为空")
    @Size(max = 1024, message = "密码密文不能超过 1024 个字符")
    private String password;
    @NotBlank(message = "验证码不能为空")
    @Size(max = 10, message = "验证码不能超过 10 个字符")
    private String captchaCode;
    @NotBlank(message = "验证码标识不能为空")
    @Size(max = 64, message = "验证码标识不能超过 64 个字符")
    private String captchaKey;
}
