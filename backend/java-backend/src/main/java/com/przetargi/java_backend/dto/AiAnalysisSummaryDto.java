package com.przetargi.java_backend.dto;

import java.time.OffsetDateTime;

public record AiAnalysisSummaryDto(
        Long id,
        Long fetchRunId,
        Integer fetchRunSeqNo,
        String fetchRunLabel,
        Long aiConfigId,
        String aiConfigName,
        String modelName,
        String mode,
        String userPrompt,
        Integer analyzedTendersCount,
        int recommendationsCount,
        int autoObservedCount,
        Integer inputTokens,
        Integer outputTokens,
        Integer thinkingTokens,
        Integer cachedTokens,
        Integer totalTokens,
        OffsetDateTime createdAt
) {}
