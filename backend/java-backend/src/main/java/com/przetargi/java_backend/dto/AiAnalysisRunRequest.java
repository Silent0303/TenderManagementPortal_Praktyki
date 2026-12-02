package com.przetargi.java_backend.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AiAnalysisRunRequest(
        Long fetchRunId,
        Long aiConfigId,
        String modelName,
        String mode,
        String userPrompt,
        String statusFilter,
        String sourceFilter,
        Integer maxTenders,
        Boolean autoObserve,
        Integer autoObserveLimit
) {}
