package com.przetargi.java_backend.dto;

import java.time.OffsetDateTime;
import java.util.List;

public record AiAnalysisDetailDto(
        Long id,
        Long fetchRunId,
        Integer fetchRunSeqNo,
        String fetchRunLabel,
        Long aiConfigId,
        String aiConfigName,
        String modelName,
        String mode,
        String userPrompt,
        String resultMarkdown,
        List<RecommendationItem> recommendations,
        List<EndpointStatItem> endpointStats,
        List<EndpointFindingItem> endpointFindings,
        UsageInfo usage,
        List<Long> autoObservedIds,
        Integer analyzedTendersCount,
        OffsetDateTime createdAt
) {
    public record RecommendationItem(
            Long tenderId,
            String externalId,
            String title,
            Integer score,
            String source,
            String sourceUrl,
            OffsetDateTime submissionDeadline,
            String confidence,
            String reason,
            String currentStatus,
            boolean autoObserved
    ) {}

    public record EndpointStatItem(
            String source,
            int tendersCount,
            double missingDeadlinePct,
            double missingOrganizationPct,
            double missingDescriptionPct,
            int avgDescriptionLength,
            int duplicateTitlesCount,
            double avgScore,
            int qualityScore
    ) {}

    public record EndpointFindingItem(
            String source,
            String severity,
            String finding
    ) {}

    public record UsageInfo(
            Integer inputTokens,
            Integer outputTokens,
            Integer thinkingTokens,
            Integer cachedTokens,
            Integer totalTokens
    ) {}

    public record RunPreviewDto(
            Long fetchRunId,
            Integer userSeqNo,
            String sourceType,
            int totalTenders,
            List<String> availableSources,
            List<String> availableStatuses,
            int estimatedTokens
    ) {}
}
