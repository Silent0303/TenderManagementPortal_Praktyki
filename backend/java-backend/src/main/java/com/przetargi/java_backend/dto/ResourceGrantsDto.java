package com.przetargi.java_backend.dto;

import java.util.List;

public record ResourceGrantsDto(
        String resourceType,
        Long resourceId,
        List<Long> roleIds,
        List<Long> groupIds,
        List<Long> userIds,
        List<Long> allVisibleRoleIds
) {}
