package com.przetargi.java_backend.dto;

public record AiAnalysisObserveResultDto(
        int addedCount,
        int alreadyObservedCount,
        int skippedCount,
        String message
) {}
