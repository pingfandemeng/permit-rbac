package com.company.permit.system.user.excel;

import com.company.permit.framework.web.ErrorCode;
import com.company.permit.framework.web.R;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class UserImportExceptionHandler {

    @ExceptionHandler(ImportFailedException.class)
    public ResponseEntity<R<UserImportResultVO>> handle(ImportFailedException e) {
        UserImportResultVO vo = new UserImportResultVO();
        vo.setSuccessCount(0);
        vo.setErrors(e.getErrors());
        R<UserImportResultVO> body = R.fail(ErrorCode.B01005);
        body.setData(vo);
        return ResponseEntity.ok(body);
    }
}
