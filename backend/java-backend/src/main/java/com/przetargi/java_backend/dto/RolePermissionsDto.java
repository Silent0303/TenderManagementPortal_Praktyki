package com.przetargi.java_backend.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record RolePermissionsDto(
        @JsonProperty("ENDPOINTS") EndpointPermissions endpoints,
        @JsonProperty("KEYWORDS") StandardPermissions keywords,
        @JsonProperty("SMTP") StandardPermissions smtp,
        @JsonProperty("AI_CONFIGS") StandardPermissions aiConfigs
) {
    public record EndpointPermissions(
            boolean use,
            boolean view,
            boolean create,
            boolean edit,
            boolean delete,
            boolean test,
            boolean allVisible
    ) {
        public static EndpointPermissions full() {
            return new EndpointPermissions(true, true, true, true, true, true, true);
        }

        public static EndpointPermissions defaultUser() {
            return new EndpointPermissions(true, false, false, false, false, false, false);
        }

        public static EndpointPermissions empty() {
            return new EndpointPermissions(false, false, false, false, false, false, false);
        }
    }

    public record StandardPermissions(
            boolean use,
            boolean view,
            boolean create,
            boolean edit,
            boolean delete,
            boolean allVisible
    ) {
        public static StandardPermissions full() {
            return new StandardPermissions(true, true, true, true, true, true);
        }

        public static StandardPermissions defaultUser() {
            return new StandardPermissions(true, false, false, false, false, false);
        }

        public static StandardPermissions empty() {
            return new StandardPermissions(false, false, false, false, false, false);
        }
    }

    public static RolePermissionsDto fullAccess() {
        return new RolePermissionsDto(
                EndpointPermissions.full(),
                StandardPermissions.full(),
                StandardPermissions.full(),
                StandardPermissions.full()
        );
    }

    public static RolePermissionsDto defaultUser() {
        return new RolePermissionsDto(
                EndpointPermissions.defaultUser(),
                StandardPermissions.defaultUser(),
                StandardPermissions.defaultUser(),
                StandardPermissions.defaultUser()
        );
    }

    public RolePermissionsDto normalized() {
        return new RolePermissionsDto(
                endpoints != null ? endpoints : EndpointPermissions.empty(),
                keywords != null ? keywords : StandardPermissions.empty(),
                smtp != null ? smtp : StandardPermissions.empty(),
                aiConfigs != null ? aiConfigs : StandardPermissions.empty()
        );
    }
}
