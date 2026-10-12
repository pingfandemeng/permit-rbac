package com.company.permit.excel;

import com.company.permit.framework.excel.ExportGuard;
import com.company.permit.framework.web.ErrorCode;
import com.company.permit.framework.web.ServiceException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class ExportGuardTest {

    @Test
    public void assertWithinLimit_五万行以内通过() {
        ExportGuard.assertWithinLimit(50000);
    }

    @Test
    public void assertWithinLimit_超过五万拒绝() {
        ServiceException ex = assertThrows(ServiceException.class, () -> ExportGuard.assertWithinLimit(50001));
        assertEquals(ErrorCode.B01007, ex.getErrorCode());
    }
}
