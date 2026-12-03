package com.przetargi.java_backend.dto;

public record CreatedReportDto(
        Long runId,
        Integer userSeqNo,
        String sourceType,
        Integer itemsCount,
        String message
) {}
