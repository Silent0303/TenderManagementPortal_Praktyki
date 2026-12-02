package com.przetargi.java_backend.service;

import com.przetargi.java_backend.dto.AppRoleDto;
import com.przetargi.java_backend.dto.AppRoleRequest;
import com.przetargi.java_backend.dto.ResourceGrantsDto;
import com.przetargi.java_backend.dto.ResourceGrantsUpdateRequest;
import com.przetargi.java_backend.dto.RolePermissionsDto;
import com.przetargi.java_backend.entity.AiConfig;
import com.przetargi.java_backend.entity.ApiEndpoint;
import com.przetargi.java_backend.entity.AppRole;
import com.przetargi.java_backend.entity.KeywordCategory;
import com.przetargi.java_backend.entity.ResourceAccessGrant;
import com.przetargi.java_backend.entity.SmtpAccount;
import com.przetargi.java_backend.entity.User;
import com.przetargi.java_backend.entity.enums.GrantTargetType;
import com.przetargi.java_backend.entity.enums.ResourceType;
import com.przetargi.java_backend.repository.AiConfigRepository;
import com.przetargi.java_backend.repository.ApiEndpointRepository;
import com.przetargi.java_backend.repository.AppRoleRepository;
import com.przetargi.java_backend.repository.KeywordCategoryRepository;
import com.przetargi.java_backend.repository.ResourceAccessGrantRepository;
import com.przetargi.java_backend.repository.SmtpAccountRepository;
import com.przetargi.java_backend.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class RoleManagementService {

    private final AppRoleRepository roleRepository;
    private final ResourceAccessGrantRepository grantRepository;
    private final UserRepository userRepository;
    private final PermissionService permissionService;
    private final ApiEndpointRepository endpointRepository;
    private final KeywordCategoryRepository keywordCategoryRepository;
    private final SmtpAccountRepository smtpAccountRepository;
    private final AiConfigRepository aiConfigRepository;

    public RoleManagementService(
            AppRoleRepository roleRepository,
            ResourceAccessGrantRepository grantRepository,
            UserRepository userRepository,
            PermissionService permissionService,
            ApiEndpointRepository endpointRepository,
            KeywordCategoryRepository keywordCategoryRepository,
            SmtpAccountRepository smtpAccountRepository,
            AiConfigRepository aiConfigRepository
    ) {
        this.roleRepository = roleRepository;
        this.grantRepository = grantRepository;
        this.userRepository = userRepository;
        this.permissionService = permissionService;
        this.endpointRepository = endpointRepository;
        this.keywordCategoryRepository = keywordCategoryRepository;
        this.smtpAccountRepository = smtpAccountRepository;
        this.aiConfigRepository = aiConfigRepository;
    }

    @Transactional(readOnly = true)
    public List<AppRoleDto> listRoles() {
        List<AppRole> roles = roleRepository.findAllByOrderByIdAsc();
        Map<Long, Long> userCountByRole = new HashMap<>();
        for (User u : userRepository.findAll()) {
            if (u.getAppRoleId() != null) {
                userCountByRole.merge(u.getAppRoleId(), 1L, Long::sum);
            }
        }
        return roles.stream()
                .map(r -> toRoleDto(r, userCountByRole.getOrDefault(r.getId(), 0L)))
                .toList();
    }

    @Transactional
    public AppRoleDto createRole(AppRoleRequest req) {
        if (req == null || req.name() == null || req.name().isBlank()) {
            throw new IllegalArgumentException("Nazwa roli jest wymagana.");
        }
        String name = req.name().trim();
        if (name.length() > 100) {
            throw new IllegalArgumentException("Nazwa roli nie może przekraczać 100 znaków.");
        }
        if (roleRepository.existsByNameIgnoreCase(name)) {
            throw new IllegalArgumentException("Rola o nazwie \"" + name + "\" już istnieje.");
        }

        AppRole role = new AppRole();
        role.setName(name);
        role.setDescription(trimOrNull(req.description()));
        role.setSystem(false);
        RolePermissionsDto perms = req.permissions() != null
                ? req.permissions().normalized()
                : RolePermissionsDto.defaultUser();
        role.setPermissionsJson(permissionService.serializePermissions(perms));
        AppRole saved = roleRepository.save(role);

        if (req.resourceGrants() != null) {
            replaceRoleResourceGrants(saved.getId(), req.resourceGrants());
        }

        return toRoleDto(saved, 0L);
    }

    @Transactional
    public AppRoleDto updateRole(Long id, AppRoleRequest req) {
        AppRole role = roleRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono roli o ID: " + id));

        boolean isAdminSystemRole = role.isSystem()
                && PermissionService.ADMIN_ROLE_NAME.equalsIgnoreCase(role.getName());

        if (isAdminSystemRole) {
            // Administrator zawsze zachowuje pełne uprawnienia i swoją nazwę
            if (req != null && req.description() != null) {
                role.setDescription(trimOrNull(req.description()));
            }
            role.setPermissionsJson(permissionService.serializePermissions(RolePermissionsDto.fullAccess()));
            AppRole saved = roleRepository.save(role);
            long count = userRepository.findAll().stream()
                    .filter(u -> Objects.equals(u.getAppRoleId(), saved.getId())).count();
            return toRoleDto(saved, count);
        }

        if (req != null && req.name() != null && !req.name().isBlank()) {
            String nextName = req.name().trim();
            if (nextName.length() > 100) {
                throw new IllegalArgumentException("Nazwa roli nie może przekraczać 100 znaków.");
            }
            if (role.isSystem() && !role.getName().equalsIgnoreCase(nextName)) {
                throw new IllegalArgumentException("Nie można zmienić nazwy roli systemowej \"" + role.getName() + "\".");
            }
            if (!role.getName().equalsIgnoreCase(nextName) && roleRepository.existsByNameIgnoreCase(nextName)) {
                throw new IllegalArgumentException("Rola o nazwie \"" + nextName + "\" już istnieje.");
            }
            role.setName(nextName);
        }

        if (req != null && req.description() != null) {
            role.setDescription(trimOrNull(req.description()));
        }

        if (req != null && req.permissions() != null) {
            role.setPermissionsJson(permissionService.serializePermissions(req.permissions().normalized()));
        }

        AppRole saved = roleRepository.save(role);

        if (req != null && req.resourceGrants() != null) {
            replaceRoleResourceGrants(saved.getId(), req.resourceGrants());
        }

        long count = userRepository.findAll().stream()
                .filter(u -> Objects.equals(u.getAppRoleId(), saved.getId())).count();
        return toRoleDto(saved, count);
    }

    @Transactional
    public void deleteRole(Long id) {
        AppRole role = roleRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono roli o ID: " + id));
        if (role.isSystem()) {
            throw new IllegalArgumentException("Nie można usunąć roli systemowej \"" + role.getName() + "\".");
        }

        Long fallbackUserRoleId = roleRepository.findByNameIgnoreCase(PermissionService.DEFAULT_USER_ROLE_NAME)
                .map(AppRole::getId)
                .orElse(null);

        List<User> affected = userRepository.findAll().stream()
                .filter(u -> Objects.equals(u.getAppRoleId(), id))
                .toList();
        for (User u : affected) {
            u.setAppRoleId(fallbackUserRoleId);
        }
        if (!affected.isEmpty()) {
            userRepository.saveAll(affected);
        }

        grantRepository.deleteByTargetTypeAndTargetId(GrantTargetType.ROLE, id);
        roleRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public ResourceGrantsDto getGrantsForResource(ResourceType type, Long resourceId) {
        List<ResourceAccessGrant> grants = grantRepository.findByResourceTypeAndResourceId(type, resourceId);
        Set<Long> roleIds = new LinkedHashSet<>();
        Set<Long> groupIds = new LinkedHashSet<>();
        Set<Long> userIds = new LinkedHashSet<>();

        for (ResourceAccessGrant g : grants) {
            switch (g.getTargetType()) {
                case ROLE -> roleIds.add(g.getTargetId());
                case GROUP -> groupIds.add(g.getTargetId());
                case USER -> userIds.add(g.getTargetId());
            }
        }

        List<Long> allVisibleRoleIds = new ArrayList<>();
        for (AppRole role : roleRepository.findAllByOrderByIdAsc()) {
            RolePermissionsDto perms = (role.isSystem() && PermissionService.ADMIN_ROLE_NAME.equalsIgnoreCase(role.getName()))
                    ? RolePermissionsDto.fullAccess()
                    : permissionService.parsePermissionsJson(role.getPermissionsJson());
            if (permissionService.hasAllVisibleInPermissions(perms, type)) {
                allVisibleRoleIds.add(role.getId());
            }
        }

        return new ResourceGrantsDto(
                type.name(),
                resourceId,
                new ArrayList<>(roleIds),
                new ArrayList<>(groupIds),
                new ArrayList<>(userIds),
                allVisibleRoleIds
        );
    }

    @Transactional
    public ResourceGrantsDto updateGrantsForResource(
            ResourceType type,
            Long resourceId,
            ResourceGrantsUpdateRequest req
    ) {
        grantRepository.deleteByResourceTypeAndResourceId(type, resourceId);
        grantRepository.flush();

        if (req != null) {
            saveTargetGrants(type, resourceId, GrantTargetType.ROLE, req.roleIds());
            saveTargetGrants(type, resourceId, GrantTargetType.GROUP, req.groupIds());
            saveTargetGrants(type, resourceId, GrantTargetType.USER, req.userIds());
        }

        return getGrantsForResource(type, resourceId);
    }

    @Transactional(readOnly = true)
    public Map<Long, ResourceGrantSummaryDto> getGrantsSummaryByType(ResourceType type) {
        List<ResourceAccessGrant> grants = grantRepository.findByResourceType(type);
        Map<Long, int[]> counts = new HashMap<>();
        for (ResourceAccessGrant g : grants) {
            int[] arr = counts.computeIfAbsent(g.getResourceId(), k -> new int[3]);
            switch (g.getTargetType()) {
                case ROLE -> arr[0]++;
                case GROUP -> arr[1]++;
                case USER -> arr[2]++;
            }
        }
        Map<Long, ResourceGrantSummaryDto> result = new LinkedHashMap<>();
        for (Map.Entry<Long, int[]> e : counts.entrySet()) {
            int[] a = e.getValue();
            result.put(e.getKey(), new ResourceGrantSummaryDto(a[0], a[1], a[2], a[0] + a[1] + a[2]));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public ResourcesCatalogDto getResourcesCatalog() {
        List<CatalogItem> endpoints = endpointRepository.findAllByOrderByIdAsc().stream()
                .map(e -> new CatalogItem(e.getId(), e.getName()))
                .toList();
        List<CatalogItem> keywords = keywordCategoryRepository.findAll().stream()
                .sorted(Comparator.comparing(KeywordCategory::getName, String.CASE_INSENSITIVE_ORDER))
                .map(k -> new CatalogItem(k.getId(), k.getName()))
                .toList();
        List<CatalogItem> smtp = smtpAccountRepository.findAllByOrderByIdAsc().stream()
                .map(s -> new CatalogItem(s.getId(), s.getName()))
                .toList();
        List<CatalogItem> ai = aiConfigRepository.findAllByOrderByIdAsc().stream()
                .map(a -> new CatalogItem(a.getId(), a.getName()))
                .toList();
        return new ResourcesCatalogDto(endpoints, keywords, smtp, ai);
    }

    private void replaceRoleResourceGrants(Long roleId, Map<String, List<Long>> grantsByType) {
        for (Map.Entry<String, List<Long>> entry : grantsByType.entrySet()) {
            ResourceType type = ResourceType.fromAny(entry.getKey());
            grantRepository.deleteByTargetTypeAndTargetIdAndResourceType(GrantTargetType.ROLE, roleId, type);
            grantRepository.flush();
            if (entry.getValue() == null || entry.getValue().isEmpty()) {
                continue;
            }
            Set<Long> uniqueIds = new LinkedHashSet<>();
            for (Long resId : entry.getValue()) {
                if (resId != null) uniqueIds.add(resId);
            }
            for (Long resId : uniqueIds) {
                grantRepository.save(new ResourceAccessGrant(type, resId, GrantTargetType.ROLE, roleId));
            }
        }
    }

    private void saveTargetGrants(
            ResourceType type,
            Long resourceId,
            GrantTargetType targetType,
            List<Long> targetIds
    ) {
        if (targetIds == null || targetIds.isEmpty()) return;
        Set<Long> unique = new LinkedHashSet<>();
        for (Long tid : targetIds) {
            if (tid != null) unique.add(tid);
        }
        for (Long tid : unique) {
            grantRepository.save(new ResourceAccessGrant(type, resourceId, targetType, tid));
        }
    }

    private AppRoleDto toRoleDto(AppRole role, long assignedUsersCount) {
        RolePermissionsDto perms = (role.isSystem() && PermissionService.ADMIN_ROLE_NAME.equalsIgnoreCase(role.getName()))
                ? RolePermissionsDto.fullAccess()
                : permissionService.parsePermissionsJson(role.getPermissionsJson());

        Map<String, List<Long>> grantsMap = new LinkedHashMap<>();
        for (ResourceType t : ResourceType.values()) {
            grantsMap.put(t.name(), new ArrayList<>());
        }
        for (ResourceAccessGrant g : grantRepository.findByTargetTypeAndTargetId(GrantTargetType.ROLE, role.getId())) {
            grantsMap.computeIfAbsent(g.getResourceType().name(), k -> new ArrayList<>()).add(g.getResourceId());
        }
        grantsMap.values().forEach(list -> list.sort(Long::compareTo));

        return new AppRoleDto(
                role.getId(),
                role.getName(),
                role.getDescription(),
                role.isSystem(),
                perms,
                assignedUsersCount,
                grantsMap,
                role.getCreatedAt(),
                role.getUpdatedAt()
        );
    }

    private String trimOrNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    public record ResourceGrantSummaryDto(int roleCount, int groupCount, int userCount, int totalCount) {}
    public record CatalogItem(Long id, String name) {}
    public record ResourcesCatalogDto(
            List<CatalogItem> endpoints,
            List<CatalogItem> keywords,
            List<CatalogItem> smtp,
            List<CatalogItem> aiConfigs
    ) {}
}
