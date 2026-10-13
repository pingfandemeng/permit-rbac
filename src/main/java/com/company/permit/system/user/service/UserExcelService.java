package com.company.permit.system.user.service;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.context.AnalysisContext;
import com.alibaba.excel.event.AnalysisEventListener;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.company.permit.framework.dataperm.DataScopeService;
import com.company.permit.framework.excel.ExcelExportHelper;
import com.company.permit.framework.excel.ExportGuard;
import com.company.permit.framework.util.SecurityUtils;
import com.company.permit.framework.web.Constants;
import com.company.permit.framework.web.ErrorCode;
import com.company.permit.framework.web.ServiceException;
import com.company.permit.system.dept.entity.SysDept;
import com.company.permit.system.dept.mapper.SysDeptMapper;
import com.company.permit.system.role.entity.SysRole;
import com.company.permit.system.role.mapper.SysRoleMapper;
import com.company.permit.system.role.support.RoleGrantPolicy;
import com.company.permit.system.user.convert.UserConvert;
import com.company.permit.system.user.dto.UserCreateDTO;
import com.company.permit.system.user.dto.UserQueryDTO;
import com.company.permit.system.user.excel.ImportFailedException;
import com.company.permit.system.user.excel.UserExportRow;
import com.company.permit.system.user.excel.UserImportResultVO;
import com.company.permit.system.user.excel.UserImportRow;
import com.company.permit.system.user.excel.UserImportValidator;
import com.company.permit.system.user.mapper.SysUserMapper;
import com.company.permit.system.user.vo.UserBO;
import com.company.permit.system.user.vo.UserVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class UserExcelService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final SysUserMapper userMapper;
    private final SysDeptMapper deptMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserService userService;
    private final DataScopeService dataScopeService;
    private final RoleGrantPolicy roleGrantPolicy;

    public void export(UserQueryDTO query, HttpServletResponse response) throws IOException {
        UserQueryDTO probe = copyQuery(query);
        probe.setPageNum(1);
        probe.setPageSize(1);
        IPage<UserBO> counted = userMapper.selectUserPage(new Page<>(1, 1), probe);
        ExportGuard.assertWithinLimit(counted.getTotal());
        List<UserExportRow> rows = new ArrayList<>();
        if (counted.getTotal() > 0) {
            int size = (int) counted.getTotal();
            IPage<UserBO> page = userMapper.selectUserPage(new Page<>(1, size), probe);
            for (UserVO vo : UserConvert.toVoList(page.getRecords())) {
                UserExportRow row = new UserExportRow();
                row.setUsername(vo.getUsername());
                row.setNickname(vo.getNickname());
                row.setDeptName(vo.getDeptName());
                row.setPhone(vo.getPhone());
                row.setStatus("0".equals(vo.getStatus()) ? "正常" : "停用");
                row.setCreateTime(vo.getCreateTime() == null ? "" : FMT.format(vo.getCreateTime()));
                rows.add(row);
            }
        }
        ExcelExportHelper.write(response, "用户数据", "用户", UserExportRow.class, rows);
    }

    public void template(HttpServletResponse response) throws IOException {
        ExcelExportHelper.write(response, "用户导入模板", "用户", UserImportRow.class, new ArrayList<UserImportRow>());
    }

    @Transactional(rollbackFor = Exception.class)
    public UserImportResultVO importUsers(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ImportFailedException(single("导入文件没有数据"));
        }
        List<UserImportRow> rows = readRows(file);
        List<String> errors = UserImportValidator.validate(rows, lookup());
        if (!errors.isEmpty()) {
            throw new ImportFailedException(errors);
        }
        int count = 0;
        for (UserImportRow row : rows) {
            try {
                userService.createUser(toCreate(row));
                count++;
            } catch (ServiceException e) {
                int line = row.getExcelRow() == null ? count + 2 : row.getExcelRow();
                throw new ImportFailedException(single("第 " + line + " 行：" + e.getMessage()));
            }
        }
        UserImportResultVO vo = new UserImportResultVO();
        vo.setSuccessCount(count);
        return vo;
    }

    private UserCreateDTO toCreate(UserImportRow row) {
        UserCreateDTO dto = new UserCreateDTO();
        dto.setUsername(row.getUsername().trim());
        dto.setNickname(row.getNickname().trim());
        dto.setPhone(trimToNull(row.getPhone()));
        dto.setEmail(trimToNull(row.getEmail()));
        SysDept dept = deptMapper.selectByKey(row.getDeptKey().trim());
        if (dept == null) {
            throw new ImportFailedException(single("第 " + lineOf(row) + " 行：部门编码不存在或已停用"));
        }
        dto.setDeptId(dept.getDeptId());
        List<Long> roleIds = new ArrayList<>();
        for (String roleKey : UserImportValidator.splitRoles(row.getRoleKeys())) {
            SysRole role = findRole(roleKey);
            if (role == null) {
                throw new ImportFailedException(single("第 " + lineOf(row) + " 行：角色编码不存在或已停用（" + roleKey + "）"));
            }
            roleIds.add(role.getRoleId());
        }
        dto.setRoleIds(roleIds);
        return dto;
    }

    private UserImportValidator.Lookup lookup() {
        return new UserImportValidator.Lookup() {
            @Override
            public boolean usernameExists(String username) {
                return userMapper.selectCountByUsername(username, null) > 0;
            }

            @Override
            public boolean phoneExists(String phone) {
                return userMapper.selectCountByPhone(phone, null) > 0;
            }

            @Override
            public Long enabledDeptId(String deptKey) {
                SysDept dept = deptMapper.selectByKey(deptKey);
                if (dept == null || !Constants.STATUS_NORMAL.equals(dept.getStatus())) {
                    return null;
                }
                return dept.getDeptId();
            }

            @Override
            public boolean deptInScope(Long deptId) {
                try {
                    dataScopeService.checkDeptInScope(deptId);
                    return true;
                } catch (ServiceException e) {
                    return false;
                }
            }

            @Override
            public Long enabledRoleId(String roleKey) {
                SysRole role = findRole(roleKey);
                if (role == null || !Constants.STATUS_NORMAL.equals(role.getStatus())) {
                    return null;
                }
                return role.getRoleId();
            }

            @Override
            public boolean canAssignRole(String roleKey) {
                if (Constants.BUILTIN_ROLE_ADMIN.equals(roleKey) && !SecurityUtils.hasWildcardPermission()) {
                    return false;
                }
                return true;
            }

            @Override
            public boolean withinOwnPermissions(String roleKey) {
                SysRole role = findRole(roleKey);
                return role != null && roleGrantPolicy.canAssign(role);
            }
        };
    }

    private SysRole findRole(String roleKey) {
        return roleMapper.selectOne(new LambdaQueryWrapper<SysRole>().eq(SysRole::getRoleKey, roleKey));
    }

    private List<UserImportRow> readRows(MultipartFile file) {
        List<UserImportRow> rows = new ArrayList<>();
        try {
            EasyExcel.read(file.getInputStream(), UserImportRow.class, new AnalysisEventListener<UserImportRow>() {
                @Override
                public void invoke(UserImportRow data, AnalysisContext context) {
                    if (isBlank(data)) {
                        return;
                    }
                    data.setExcelRow(context.readRowHolder().getRowIndex() + 1);
                    rows.add(data);
                }

                @Override
                public void doAfterAllAnalysed(AnalysisContext context) {
                }
            }).sheet().doRead();
        } catch (ImportFailedException e) {
            throw e;
        } catch (Exception e) {
            throw new ServiceException(ErrorCode.B01005, "无法解析 Excel，请下载模板后重试");
        }
        return rows;
    }

    private boolean isBlank(UserImportRow row) {
        return !StringUtils.hasText(row.getUsername())
                && !StringUtils.hasText(row.getNickname())
                && !StringUtils.hasText(row.getPhone())
                && !StringUtils.hasText(row.getEmail())
                && !StringUtils.hasText(row.getDeptKey())
                && !StringUtils.hasText(row.getRoleKeys());
    }

    private UserQueryDTO copyQuery(UserQueryDTO query) {
        UserQueryDTO copy = new UserQueryDTO();
        if (query != null) {
            copy.setUsername(query.getUsername());
            copy.setPhone(query.getPhone());
            copy.setStatus(query.getStatus());
            copy.setDeptId(query.getDeptId());
        }
        return copy;
    }

    private int lineOf(UserImportRow row) {
        return row.getExcelRow() == null ? 2 : row.getExcelRow();
    }

    private List<String> single(String message) {
        List<String> list = new ArrayList<>();
        list.add(message);
        return list;
    }

    private String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }
}
