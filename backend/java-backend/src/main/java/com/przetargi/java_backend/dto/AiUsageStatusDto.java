package com.przetargi.java_backend.dto;

import java.util.List;

public record AiUsageStatusDto(
        long dailyAnalysesUsed,
        Integer dailyAnalysisLimit,
        long monthlyTokensUsed,
        Long monthlyTokenLimit,
        List<ConfigLimitItem> configLimits
) {
    public record ConfigLimitItem(
            Long aiConfigId,
            String name,
            long monthlyTokensUsed,
            Long monthlyTokenLimit
    ) {}
}
