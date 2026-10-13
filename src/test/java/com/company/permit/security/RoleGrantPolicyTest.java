package com.company.permit.security;

import com.company.permit.system.role.support.RoleGrantPolicy;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoleGrantPolicyTest {

    @Test
    void aRoleWithNoPermissionsIsWithinAnyOperator() {
        assertTrue(RoleGrantPolicy.permsWithin(Collections.emptySet(), Collections.emptySet()));
        assertTrue(RoleGrantPolicy.permsWithin(Collections.emptySet(), Collections.singleton("")));
        assertTrue(RoleGrantPolicy.permsWithin(Collections.emptySet(), null));
    }

    @Test
    void equalOrFewerPermissionsAreWithin() {
        HashSet<String> operator = new HashSet<>(Arrays.asList("system:user:list", "system:user:add"));
        assertTrue(RoleGrantPolicy.permsWithin(operator, Collections.singleton("system:user:list")));
        assertTrue(RoleGrantPolicy.permsWithin(operator, operator));
    }

    @Test
    void oneExtraPermissionIsNotWithin() {
        HashSet<String> operator = new HashSet<>(Collections.singleton("system:user:list"));
        assertFalse(RoleGrantPolicy.permsWithin(operator,
                Arrays.asList("system:user:list", "system:role:list")));
        assertFalse(RoleGrantPolicy.permsWithin(Collections.emptySet(), Collections.singleton("system:user:list")));
        assertFalse(RoleGrantPolicy.permsWithin(null, Collections.singleton("system:user:list")));
    }

    @Test
    void blankPermissionIdentifiersAreIgnored() {
        assertTrue(RoleGrantPolicy.permsWithin(Collections.emptySet(), Arrays.asList(null, "", "  ")));
    }
}
