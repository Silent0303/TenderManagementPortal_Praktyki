package com.przetargi.java_backend.entity.enums;

import java.util.Locale;

public enum ResourceType {
    ENDPOINT("ENDPOINTS"),
    KEYWORD_CATEGORY("KEYWORDS"),
    SMTP_ACCOUNT("SMTP"),
    AI_CONFIG("AI_CONFIGS");

    private final String permissionKey;

    ResourceType(String permissionKey) {
        this.permissionKey = permissionKey;
    }

    public String permissionKey() {
        return permissionKey;
    }

    public static ResourceType fromAny(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Nie podano typu zasobu.");
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "ENDPOINT", "ENDPOINTS" -> ENDPOINT;
            case "KEYWORD", "KEYWORDS", "KEYWORD_CATEGORY", "KEYWORD_CATEGORIES" -> KEYWORD_CATEGORY;
            case "SMTP", "SMTP_ACCOUNT", "SMTP_ACCOUNTS" -> SMTP_ACCOUNT;
            case "AI", "AI_CONFIG", "AI_CONFIGS" -> AI_CONFIG;
            default -> throw new IllegalArgumentException("Nieznany typ zasobu: " + raw);
        };
    }
}
