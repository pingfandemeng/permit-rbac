package com.company.permit.dataperm;

import com.company.permit.framework.dataperm.DataScopeContext;
import com.company.permit.framework.dataperm.DataScopeInfo;
import com.company.permit.framework.dataperm.DataScopeMerger;
import com.company.permit.framework.dataperm.PermitDataPermissionHandler;
import net.sf.jsqlparser.expression.Expression;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DataScopeSqlTest {

    private static final String USER_PAGE =
            "com.company.permit.system.user.mapper.SysUserMapper.selectUserPage";

    @AfterEach
    public void clear() {
        DataScopeContext.remove();
    }

    @Test
    public void denyAll_追加1等于2() {
        DataScopeInfo info = new DataScopeInfo();
        info.setUserId(8L);
        info.setDeptId(100L);
        DataScopeContext.set(info);
        Expression expr = new PermitDataPermissionHandler().getSqlSegment(null, USER_PAGE);
        assertTrue(expr.toString().replace(" ", "").contains("1=2"));
    }

    @Test
    public void allScope_不追加条件() {
        DataScopeInfo info = new DataScopeInfo();
        info.setAll(true);
        info.setUserId(1L);
        DataScopeContext.set(info);
        assertNull(new PermitDataPermissionHandler().getSqlSegment(null, USER_PAGE));
    }

    @Test
    public void mergeScope_未知范围_拒绝全部() {
        DataScopeInfo info = DataScopeMerger.merge(8L, 100L,
                Collections.singletonList(new DataScopeMerger.RoleScope(9L, "9")),
                id -> Collections.emptySet(), id -> Collections.emptySet());
        assertTrue(info.denyAll());
    }

    @Test
    public void mergeScope_自定义部门为空_拒绝全部() {
        DataScopeInfo info = DataScopeMerger.merge(8L, 100L,
                Collections.singletonList(new DataScopeMerger.RoleScope(5L, "5")),
                id -> Collections.emptySet(), id -> Collections.emptySet());
        assertTrue(info.denyAll());
    }
}
