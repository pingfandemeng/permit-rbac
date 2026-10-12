package com.company.permit.framework.excel;

import com.company.permit.framework.web.ErrorCode;
import com.company.permit.framework.web.ServiceException;

public final class ExportGuard {
    public static final int MAX_ROWS = 50000;

    private ExportGuard() {
    }

    public static void assertWithinLimit(long total) {
        if (total > MAX_ROWS) {
            throw new ServiceException(ErrorCode.B01007);
        }
    }
}
