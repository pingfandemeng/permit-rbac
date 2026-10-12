package com.company.permit.framework.web;

import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 兜底未匹配的 /api 路径。否则请求会落到静态资源处理器，其异常不经过全局异常处理，匿名访问会得到 500。
 */
@Hidden
@RestController
public class ApiFallbackController {

    @RequestMapping("/api/**")
    public ResponseEntity<R<Void>> notFound() {
        return ResponseEntity.status(ErrorCode.C01005.getHttpStatus()).body(R.fail(ErrorCode.C01005));
    }
}
