package com.company.permit.system.role.support;

import cn.dev33.satoken.stp.StpUtil;
import com.company.permit.framework.dataperm.DataScopeInfo;
import com.company.permit.framework.dataperm.DataScopeMerger;
import com.company.permit.framework.dataperm.DataScopeService;
import com.company.permit.framework.util.SecurityUtils;
import com.company.permit.framework.web.Constants;
import com.company.permit.framework.web.ErrorCode;
import com.company.permit.framework.web.ServiceException;
import com.company.permit.system.menu.entity.SysMenu;
import com.company.permit.system.menu.mapper.SysMenuMapper;
import com.company.permit.system.role.entity.SysRole;
import com.company.permit.system.role.mapper.SysRoleMenuMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 操作员只能分配权限不超过自己的角色。超管（通配权限）不受限。
 * 比较的是菜单与按钮权限标识；数据范围仅限制「全部数据」——自己不是全部数据的人不能把全部数据的角色发出去。
 */
@Service
@RequiredArgsConstructor
public class RoleGrantPolicy {

    private final SysRoleMenuMapper roleMenuMapper;
    private final SysMenuMapper menuMapper;
    private final DataScopeService dataScopeService;

    /**
     * 角色权限是否被操作员权限覆盖。空白权限标识忽略。
     */
    public static boolean permsWithin(Set<String> operatorPerms, Collection<String> rolePerms) {
        if (rolePerms == null || rolePerms.isEmpty()) {
            return true;
        }
        for (String perm : rolePerms) {
            if (perm == null || perm.trim().isEmpty()) {
                continue;
            }
            if (operatorPerms == null || !operatorPerms.contains(perm)) {
                return false;
            }
        }
        return true;
    }

    public boolean canAssign(SysRole role) {
        if (role == null || !Constants.STATUS_NORMAL.equals(role.getStatus())) {
            return false;
        }
        return block(role) == Block.NONE;
    }

    public void checkAssignable(SysRole role) {
        if (role == null || !Constants.STATUS_NORMAL.equals(role.getStatus())) {
            throw new ServiceException(ErrorCode.C01003, "角色不存在或已停用");
        }
        reject(block(role));
    }

    /**
     * 给角色保存菜单时，新的权限集合不能超出操作员。否则可以先把角色加上自己没有的权限，再分配给别人。
     */
    public void checkMenus(List<Long> menuIds) {
        if (SecurityUtils.hasWildcardPermission()) {
            return;
        }
        if (!permsWithin(operatorPerms(), permsOfMenus(menuIds))) {
            throw new ServiceException(ErrorCode.B02009, "不能授予超出自身权限的菜单");
        }
    }

    private void reject(Block block) {
        if (block == Block.ADMIN) {
            throw new ServiceException(ErrorCode.A01003, "不能分配超级管理员角色");
        }
        if (block == Block.ALL_DATA) {
            throw new ServiceException(ErrorCode.B02009, "不能分配数据范围为全部的角色");
        }
        if (block == Block.PERMS) {
            throw new ServiceException(ErrorCode.B02009);
        }
    }

    private Block block(SysRole role) {
        if (SecurityUtils.hasWildcardPermission()) {
            return Block.NONE;
        }
        if (Constants.BUILTIN_ROLE_ADMIN.equals(role.getRoleKey())) {
            return Block.ADMIN;
        }
        if (DataScopeMerger.ALL.equals(role.getDataScope()) && !operatorHasAllData()) {
            return Block.ALL_DATA;
        }
        if (!permsWithin(operatorPerms(), permsOfRole(role.getRoleId()))) {
            return Block.PERMS;
        }
        return Block.NONE;
    }

    private boolean operatorHasAllData() {
        Long loginId = SecurityUtils.getLoginId();
        if (loginId == null) {
            return false;
        }
        DataScopeInfo info = dataScopeService.buildContext(loginId);
        return info != null && info.isAll();
    }

    private Set<String> operatorPerms() {
        if (!StpUtil.isLogin()) {
            return Collections.emptySet();
        }
        return new HashSet<>(StpUtil.getPermissionList());
    }

    private Set<String> permsOfRole(Long roleId) {
        return permsOfMenus(roleMenuMapper.selectMenuIdsByRoleId(roleId));
    }

    private Set<String> permsOfMenus(List<Long> menuIds) {
        Set<String> perms = new HashSet<>();
        if (menuIds == null || menuIds.isEmpty()) {
            return perms;
        }
        List<SysMenu> menus = menuMapper.selectBatchIds(menuIds);
        if (menus == null) {
            return perms;
        }
        for (SysMenu menu : menus) {
            if (menu.getPerms() != null && !menu.getPerms().trim().isEmpty()) {
                perms.add(menu.getPerms().trim());
            }
        }
        return perms;
    }

    private enum Block {
        NONE, ADMIN, ALL_DATA, PERMS
    }
}
