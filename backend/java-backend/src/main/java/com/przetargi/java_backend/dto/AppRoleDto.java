package com.przetargi.java_backend.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public record AppRoleDto(
        Long id,
        String name,
        String description,
        boolean isSystem,
        RolePermissionsDto permissions,
        long assignedUsersCount,
        Map<String, List<Long>> resourceGrants,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {}
