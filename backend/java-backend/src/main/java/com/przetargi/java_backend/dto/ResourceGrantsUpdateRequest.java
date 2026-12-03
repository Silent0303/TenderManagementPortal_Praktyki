package com.przetargi.java_backend.dto;

import java.util.List;

public record ResourceGrantsUpdateRequest(
        List<Long> roleIds
) {}
