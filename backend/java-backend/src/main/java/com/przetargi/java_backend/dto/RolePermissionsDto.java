package com.przetargi.java_backend.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record RolePermissionsDto(
        @JsonProperty("ENDPOINTS") ResourcePermission endpoints,
        @JsonProperty("KEYWORDS") ResourcePermission keywords,
        @JsonProperty("SMTP") ResourcePermission smtp,
        @JsonProperty("AI_CONFIGS") ResourcePermission aiConfigs
) {
    public record ResourcePermission(
            boolean use,
            boolean view,
            boolean manage,
            boolean allVisible
    ) {
        public static ResourcePermission full() {
            return new ResourcePermission(true, true, true, true);
        }

        public static ResourcePermission defaultUser() {
            return new ResourcePermission(true, false, false, false);
        }

        public static ResourcePermission empty() {
            return new ResourcePermission(false, false, false, false);
        }

        /**
         * Wymusza niezmiennik zależności: Zarządzanie (manage) zawsze wymaga Podglądu (view).
         */
        public ResourcePermission normalized() {
            boolean effectiveView = view || manage;
            return new ResourcePermission(use, effectiveView, manage, allVisible);
        }
    }

    public static RolePermissionsDto fullAccess() {
        return new RolePermissionsDto(
                ResourcePermission.full(),
                ResourcePermission.full(),
                ResourcePermission.full(),
                ResourcePermission.full()
        );
    }

    public static RolePermissionsDto defaultUser() {
        return new RolePermissionsDto(
                ResourcePermission.defaultUser(),
                ResourcePermission.defaultUser(),
                ResourcePermission.defaultUser(),
                ResourcePermission.defaultUser()
        );
    }

    public RolePermissionsDto normalized() {
        return new RolePermissionsDto(
                endpoints != null ? endpoints.normalized() : ResourcePermission.empty(),
                keywords != null ? keywords.normalized() : ResourcePermission.empty(),
                smtp != null ? smtp.normalized() : ResourcePermission.empty(),
                aiConfigs != null ? aiConfigs.normalized() : ResourcePermission.empty()
        );
    }
}
