package com.przetargi.java_backend.dto;

import java.util.List;
import java.util.Map;

public record AppRoleRequest(
        String name,
        String description,
        RolePermissionsDto permissions,
        Map<String, List<Long>> resourceGrants
) {}
