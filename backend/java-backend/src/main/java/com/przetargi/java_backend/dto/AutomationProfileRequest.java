package com.przetargi.java_backend.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AutomationProfileRequest(
        String name,
        Boolean enabled,
        String scheduleType,
        String cronTime,
        Integer intervalMinutes,
        Long smtpAccountId,
        String matchMode,
        String endpointIds,
        String categoryIds,
        String recipientEmails,
        Boolean notificationsEnabled,
        String categoryQuery,
        Boolean useCategoryQuery,
        Boolean abortOnEndpointError
) {
    public AutomationProfileRequest(
            String name,
            Boolean enabled,
            String scheduleType,
            String cronTime,
            Integer intervalMinutes,
            Long smtpAccountId,
            String matchMode,
            String endpointIds,
            String categoryIds,
            String recipientEmails,
            Boolean notificationsEnabled,
            String categoryQuery,
            Boolean useCategoryQuery
    ) {
        this(
                name,
                enabled,
                scheduleType,
                cronTime,
                intervalMinutes,
                smtpAccountId,
                matchMode,
                endpointIds,
                categoryIds,
                recipientEmails,
                notificationsEnabled,
                categoryQuery,
                useCategoryQuery,
                false
        );
    }
}
