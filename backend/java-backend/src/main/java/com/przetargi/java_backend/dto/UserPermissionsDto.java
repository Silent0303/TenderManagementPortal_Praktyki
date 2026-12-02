package com.przetargi.java_backend.dto;

import java.util.List;
import java.util.Map;

public record UserPermissionsDto(
        Long userId,
        String username,
        String systemRole,
        boolean isAdmin,
        Long appRoleId,
        String appRoleName,
        RolePermissionsDto permissions,
        Map<String, Boolean> allVisibleByType,
        Map<String, List<Long>> accessibleResourceIds
) {}
