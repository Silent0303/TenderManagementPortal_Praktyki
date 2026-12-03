package com.przetargi.java_backend.service;

import com.przetargi.java_backend.dto.RolePermissionsDto;
import com.przetargi.java_backend.dto.UserPermissionsDto;
import com.przetargi.java_backend.entity.AiConfig;
import com.przetargi.java_backend.entity.ApiEndpoint;
import com.przetargi.java_backend.entity.AppRole;
import com.przetargi.java_backend.entity.KeywordCategory;
import com.przetargi.java_backend.entity.ResourceAccessGrant;
import com.przetargi.java_backend.entity.SmtpAccount;
import com.przetargi.java_backend.entity.User;
import com.przetargi.java_backend.entity.enums.GrantTargetType;
import com.przetargi.java_backend.entity.enums.ResourceAction;
import com.przetargi.java_backend.entity.enums.ResourceType;
import com.przetargi.java_backend.entity.enums.Role;
import com.przetargi.java_backend.repository.AiConfigRepository;
import com.przetargi.java_backend.repository.ApiEndpointRepository;
import com.przetargi.java_backend.repository.AppRoleRepository;
import com.przetargi.java_backend.repository.KeywordCategoryRepository;
import com.przetargi.java_backend.repository.ResourceAccessGrantRepository;
import com.przetargi.java_backend.repository.SmtpAccountRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PermissionService {

    public static final String ADMIN_ROLE_NAME = "Administrator";
    public static final String DEFAULT_USER_ROLE_NAME = "Użytkownik";

    private final AppRoleRepository appRoleRepository;
    private final ResourceAccessGrantRepository grantRepository;
    private final ApiEndpointRepository endpointRepository;
    private final KeywordCategoryRepository keywordCategoryRepository;
    private final SmtpAccountRepository smtpAccountRepository;
    private final AiConfigRepository aiConfigRepository;
    private final ObjectMapper objectMapper;

    public PermissionService(
            AppRoleRepository appRoleRepository,
            ResourceAccessGrantRepository grantRepository,
            ApiEndpointRepository endpointRepository,
            KeywordCategoryRepository keywordCategoryRepository,
            SmtpAccountRepository smtpAccountRepository,
            AiConfigRepository aiConfigRepository,
            ObjectMapper objectMapper
    ) {
        this.appRoleRepository = appRoleRepository;
        this.grantRepository = grantRepository;
        this.endpointRepository = endpointRepository;
        this.keywordCategoryRepository = keywordCategoryRepository;
        this.smtpAccountRepository = smtpAccountRepository;
        this.aiConfigRepository = aiConfigRepository;
        this.objectMapper = objectMapper;
    }

    public boolean isAdmin(User user) {
        return user != null && user.getRole() == Role.ROLE_ADMIN;
    }

    /**
     * Bezpieczny odczyt zarówno nowego formatu ({use, view, manage, allVisible}),
     * jak i starszego formatu z polami create/edit/delete (traktuje którekolwiek true jako manage=true i view=true).
     */
    public RolePermissionsDto parsePermissionsJson(String json) {
        if (json == null || json.isBlank()) {
            return RolePermissionsDto.defaultUser();
        }
        try {
            JsonNode root = objectMapper.readTree(json);
            if (root == null || !root.isObject()) {
                return RolePermissionsDto.defaultUser();
            }
            return new RolePermissionsDto(
                    parseSection(root.path("ENDPOINTS")),
                    parseSection(root.path("KEYWORDS")),
                    parseSection(root.path("SMTP")),
                    parseSection(root.path("AI_CONFIGS"))
            ).normalized();
        } catch (Exception e) {
            return RolePermissionsDto.defaultUser();
        }
    }

    private RolePermissionsDto.ResourcePermission parseSection(JsonNode sectionNode) {
        if (sectionNode == null || sectionNode.isMissingNode() || sectionNode.isNull() || !sectionNode.isObject()) {
            return RolePermissionsDto.ResourcePermission.empty();
        }
        boolean use = sectionNode.path("use").asBoolean(false);
        boolean allVisible = sectionNode.path("allVisible").asBoolean(false);
        boolean legacyManage = sectionNode.path("create").asBoolean(false)
                || sectionNode.path("edit").asBoolean(false)
                || sectionNode.path("delete").asBoolean(false);
        boolean manage = sectionNode.has("manage")
                ? sectionNode.path("manage").asBoolean(false)
                : legacyManage;
        boolean view = sectionNode.path("view").asBoolean(false) || manage;
        return new RolePermissionsDto.ResourcePermission(use, view, manage, allVisible);
    }

    public String serializePermissions(RolePermissionsDto permissions) {
        RolePermissionsDto safe = permissions != null ? permissions.normalized() : RolePermissionsDto.defaultUser();
        return objectMapper.writeValueAsString(safe);
    }

    @Transactional(readOnly = true)
    public AppRole resolveAppRole(User user) {
        if (user == null) {
            return null;
        }
        if (user.getAppRoleId() != null) {
            return appRoleRepository.findById(user.getAppRoleId()).orElse(null);
        }
        String fallbackName = isAdmin(user) ? ADMIN_ROLE_NAME : DEFAULT_USER_ROLE_NAME;
        return appRoleRepository.findByNameIgnoreCase(fallbackName).orElse(null);
    }

    @Transactional(readOnly = true)
    public RolePermissionsDto resolvePermissions(User user) {
        if (isAdmin(user)) {
            return RolePermissionsDto.fullAccess();
        }
        AppRole role = resolveAppRole(user);
        if (role == null) {
            return RolePermissionsDto.defaultUser();
        }
        if (role.isSystem() && ADMIN_ROLE_NAME.equalsIgnoreCase(role.getName())) {
            return RolePermissionsDto.fullAccess();
        }
        return parsePermissionsJson(role.getPermissionsJson());
    }

    @Transactional(readOnly = true)
    public boolean hasAction(User user, ResourceType type, ResourceAction action) {
        if (user == null || type == null || action == null) {
            return false;
        }
        if (isAdmin(user)) {
            return true;
        }
        RolePermissionsDto perms = resolvePermissions(user);
        return hasActionInPermissions(perms, type, action);
    }

    public boolean hasActionInPermissions(RolePermissionsDto perms, ResourceType type, ResourceAction action) {
        if (perms == null || type == null || action == null) {
            return false;
        }
        RolePermissionsDto.ResourcePermission section = getSection(perms, type);
        if (section == null) {
            return false;
        }
        return switch (action) {
            case USE -> section.use();
            case VIEW -> section.view() || section.manage();
            case MANAGE -> section.manage();
        };
    }

    private RolePermissionsDto.ResourcePermission getSection(RolePermissionsDto perms, ResourceType type) {
        return switch (type) {
            case ENDPOINT -> perms.endpoints();
            case KEYWORD_CATEGORY -> perms.keywords();
            case SMTP_ACCOUNT -> perms.smtp();
            case AI_CONFIG -> perms.aiConfigs();
        };
    }

    @Transactional(readOnly = true)
    public boolean hasAnyAction(User user, ResourceType type, ResourceAction... actions) {
        if (user == null || type == null || actions == null) {
            return false;
        }
        if (isAdmin(user)) {
            return true;
        }
        RolePermissionsDto perms = resolvePermissions(user);
        for (ResourceAction action : actions) {
            if (hasActionInPermissions(perms, type, action)) {
                return true;
            }
        }
        return false;
    }

    @Transactional(readOnly = true)
    public void requireAction(User user, ResourceType type, ResourceAction action) {
        if (!hasAction(user, type, action)) {
            throw new AccessDeniedException(buildDeniedActionMessage(type, action));
        }
    }

    @Transactional(readOnly = true)
    public void requireAnyAction(User user, ResourceType type, ResourceAction... actions) {
        if (!hasAnyAction(user, type, actions)) {
            throw new AccessDeniedException("Brak uprawnień do wykonania tej operacji na zasobie: " + describeResource(type) + ".");
        }
    }

    @Transactional(readOnly = true)
    public boolean hasAllVisible(User user, ResourceType type) {
        if (user == null || type == null) {
            return false;
        }
        if (isAdmin(user)) {
            return true;
        }
        RolePermissionsDto perms = resolvePermissions(user);
        return hasAllVisibleInPermissions(perms, type);
    }

    public boolean hasAllVisibleInPermissions(RolePermissionsDto perms, ResourceType type) {
        if (perms == null || type == null) return false;
        RolePermissionsDto.ResourcePermission section = getSection(perms, type);
        return section != null && section.allVisible();
    }

    /**
     * Dostęp do konkretnego obiektu WYŁĄCZNIE na podstawie roli użytkownika:
     * allVisible na roli LUB grant (target_type = ROLE, target_id = appRoleId).
     */
    @Transactional(readOnly = true)
    public boolean canAccessResource(User user, ResourceType type, Long resourceId) {
        if (user == null || type == null || resourceId == null) {
            return false;
        }
        if (hasAllVisible(user, type)) {
            return true;
        }
        Long appRoleId = resolveEffectiveAppRoleId(user);
        return appRoleId != null
                && grantRepository.existsByResourceTypeAndResourceIdAndTargetTypeAndTargetId(
                        type, resourceId, GrantTargetType.ROLE, appRoleId
                );
    }

    @Transactional(readOnly = true)
    public void requireResourceAccess(User user, ResourceType type, Long resourceId) {
        if (!canAccessResource(user, type, resourceId)) {
            throw new AccessDeniedException(
                    "Brak dostępu do zasobu (" + describeResource(type) + " #" + resourceId + ")."
            );
        }
    }

    @Transactional(readOnly = true)
    public void requireUseAndAccess(User user, ResourceType type, Collection<Long> resourceIds) {
        if (resourceIds == null || resourceIds.isEmpty()) {
            return;
        }
        requireAction(user, type, ResourceAction.USE);
        if (hasAllVisible(user, type)) {
            return;
        }
        Set<Long> allowed = getRoleGrantedResourceIds(user, type);
        for (Long id : resourceIds) {
            if (id != null && !allowed.contains(id)) {
                throw new AccessDeniedException(
                        "Brak uprawnień do użycia zasobu (" + describeResource(type) + " #" + id + ")."
                );
            }
        }
    }

    @Transactional(readOnly = true)
    public Set<Long> getAccessibleResourceIds(User user, ResourceType type) {
        if (user == null || type == null) {
            return Set.of();
        }
        if (hasAllVisible(user, type)) {
            return getAllExistingResourceIds(type);
        }
        return getRoleGrantedResourceIds(user, type);
    }

    @Transactional(readOnly = true)
    public <T> List<T> filterAccessible(
            User user,
            ResourceType type,
            List<T> items,
            Function<T, Long> idExtractor
    ) {
        if (items == null || items.isEmpty() || user == null || type == null) {
            return List.of();
        }
        if (hasAllVisible(user, type)) {
            return items;
        }
        Set<Long> allowedIds = getRoleGrantedResourceIds(user, type);
        if (allowedIds.isEmpty()) {
            return List.of();
        }
        List<T> filtered = new ArrayList<>();
        for (T item : items) {
            Long id = idExtractor.apply(item);
            if (id != null && allowedIds.contains(id)) {
                filtered.add(item);
            }
        }
        return filtered;
    }

    /**
     * Przy tworzeniu nowego zasobu przez nie-admina dodaje grant wyłącznie dla roli twórcy,
     * jeśli ta rola nie ma włączonego allVisible.
     */
    @Transactional
    public void grantCreatorAccess(User user, ResourceType type, Long resourceId) {
        if (user == null || type == null || resourceId == null || isAdmin(user) || hasAllVisible(user, type)) {
            return;
        }
        Long appRoleId = resolveEffectiveAppRoleId(user);
        if (appRoleId != null
                && !grantRepository.existsByResourceTypeAndResourceIdAndTargetTypeAndTargetId(
                        type, resourceId, GrantTargetType.ROLE, appRoleId)) {
            grantRepository.save(new ResourceAccessGrant(type, resourceId, GrantTargetType.ROLE, appRoleId));
        }
    }

    @Transactional
    public void cleanupResourceGrants(ResourceType type, Long resourceId) {
        if (type == null || resourceId == null) {
            return;
        }
        grantRepository.deleteByResourceTypeAndResourceId(type, resourceId);
    }

    @Transactional(readOnly = true)
    public UserPermissionsDto buildUserPermissionsDto(User user) {
        boolean admin = isAdmin(user);
        AppRole appRole = resolveAppRole(user);
        RolePermissionsDto perms = resolvePermissions(user);

        Map<String, Boolean> allVisibleByType = new LinkedHashMap<>();
        Map<String, List<Long>> accessibleIdsByType = new LinkedHashMap<>();

        for (ResourceType type : ResourceType.values()) {
            boolean allVis = admin || hasAllVisibleInPermissions(perms, type);
            allVisibleByType.put(type.name(), allVis);
            if (allVis) {
                accessibleIdsByType.put(type.name(), List.of());
            } else {
                List<Long> ids = new ArrayList<>(getRoleGrantedResourceIds(user, type));
                ids.sort(Long::compareTo);
                accessibleIdsByType.put(type.name(), ids);
            }
        }

        return new UserPermissionsDto(
                user.getId(),
                user.getUsername(),
                user.getRole() != null ? user.getRole().name() : Role.ROLE_USER.name(),
                admin,
                appRole != null ? appRole.getId() : user.getAppRoleId(),
                appRole != null ? appRole.getName() : (admin ? ADMIN_ROLE_NAME : DEFAULT_USER_ROLE_NAME),
                perms,
                allVisibleByType,
                accessibleIdsByType
        );
    }

    private Set<Long> getRoleGrantedResourceIds(User user, ResourceType type) {
        Set<Long> allowed = new LinkedHashSet<>();
        Long appRoleId = resolveEffectiveAppRoleId(user);
        if (appRoleId != null) {
            for (ResourceAccessGrant g : grantRepository.findByTargetTypeAndTargetIdAndResourceType(
                    GrantTargetType.ROLE, appRoleId, type)) {
                allowed.add(g.getResourceId());
            }
        }
        return allowed;
    }

    private Long resolveEffectiveAppRoleId(User user) {
        if (user == null) return null;
        if (user.getAppRoleId() != null) return user.getAppRoleId();
        AppRole resolved = resolveAppRole(user);
        return resolved != null ? resolved.getId() : null;
    }

    private Set<Long> getAllExistingResourceIds(ResourceType type) {
        return switch (type) {
            case ENDPOINT -> endpointRepository.findAll().stream()
                    .map(ApiEndpoint::getId).collect(Collectors.toCollection(LinkedHashSet::new));
            case KEYWORD_CATEGORY -> keywordCategoryRepository.findAll().stream()
                    .map(KeywordCategory::getId).collect(Collectors.toCollection(LinkedHashSet::new));
            case SMTP_ACCOUNT -> smtpAccountRepository.findAll().stream()
                    .map(SmtpAccount::getId).collect(Collectors.toCollection(LinkedHashSet::new));
            case AI_CONFIG -> aiConfigRepository.findAll().stream()
                    .map(AiConfig::getId).collect(Collectors.toCollection(LinkedHashSet::new));
        };
    }

    private String describeResource(ResourceType type) {
        return switch (type) {
            case ENDPOINT -> "Endpointy";
            case KEYWORD_CATEGORY -> "Słowa kluczowe";
            case SMTP_ACCOUNT -> "Konta SMTP";
            case AI_CONFIG -> "Integracje AI";
        };
    }

    private String buildDeniedActionMessage(ResourceType type, ResourceAction action) {
        String actionLabel = switch (action) {
            case USE -> "używania";
            case VIEW -> "podglądu";
            case MANAGE -> "zarządzania";
        };
        return "Brak uprawnień do " + actionLabel + " zasobu: " + describeResource(type) + ".";
    }
}
