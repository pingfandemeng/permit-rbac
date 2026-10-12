package com.company.permit.system.user.excel;

import com.company.permit.framework.web.ErrorCode;

import java.util.List;

public class ImportFailedException extends RuntimeException {
    private final List<String> errors;

    public ImportFailedException(List<String> errors) {
        super(ErrorCode.B01005.getMsg());
        this.errors = errors;
    }

    public List<String> getErrors() {
        return errors;
    }
}
