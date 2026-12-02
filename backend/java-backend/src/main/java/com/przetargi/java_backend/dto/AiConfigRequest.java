package com.przetargi.java_backend.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AiConfigRequest(
        String name,
        String provider,
        String baseUrl,
        String apiKey,
        String defaultModel,
        Boolean active,
        Boolean isDefault,
        Long monthlyTokenLimit
) {
    public AiConfigRequest(
            String name,
            String provider,
            String baseUrl,
            String apiKey,
            String defaultModel,
            Boolean active,
            Boolean isDefault
    ) {
        this(name, provider, baseUrl, apiKey, defaultModel, active, isDefault, null);
    }
}