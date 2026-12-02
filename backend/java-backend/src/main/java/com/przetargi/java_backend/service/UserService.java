package com.przetargi.java_backend.service;

import com.przetargi.java_backend.entity.AppRole;
import com.przetargi.java_backend.entity.User;
import com.przetargi.java_backend.entity.enums.GrantTargetType;
import com.przetargi.java_backend.entity.enums.Role;
import com.przetargi.java_backend.repository.AppRoleRepository;
import com.przetargi.java_backend.repository.ResourceAccessGrantRepository;
import com.przetargi.java_backend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AppRoleRepository appRoleRepository;
    private final ResourceAccessGrantRepository grantRepository;

    @Autowired
    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AppRoleRepository appRoleRepository,
            ResourceAccessGrantRepository grantRepository
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.appRoleRepository = appRoleRepository;
        this.grantRepository = grantRepository;
    }

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this(userRepository, passwordEncoder, null, null);
    }

    @Transactional(readOnly = true)
    public List<UserSummary> getAllUsers() {
        Map<Long, String> roleNamesById = new HashMap<>();
        if (appRoleRepository != null) {
            for (AppRole r : appRoleRepository.findAll()) {
                roleNamesById.put(r.getId(), r.getName());
            }
        }
        return userRepository.findAll().stream()
                .map(u -> UserSummary.fromEntity(u, u.getAppRoleId() != null ? roleNamesById.get(u.getAppRoleId()) : null))
                .toList();
    }

    @Transactional
    public UserSummary createUser(String username, String email, String password, String roleStr) {
        return createUser(username, email, password, roleStr, null, null, null);
    }

    @Transactional
    public UserSummary createUser(
            String username,
            String email,
            String password,
            String roleStr,
            Integer aiDailyAnalysisLimit,
            Long aiMonthlyTokenLimit
    ) {
        return createUser(username, email, password, roleStr, null, aiDailyAnalysisLimit, aiMonthlyTokenLimit);
    }

    @Transactional
    public UserSummary createUser(
            String username,
            String email,
            String password,
            String roleStr,
            Long appRoleId,
            Integer aiDailyAnalysisLimit,
            Long aiMonthlyTokenLimit
    ) {
        validateAiLimits(aiDailyAnalysisLimit, aiMonthlyTokenLimit);
        String trimmedUsername = username.trim();
        String trimmedEmail = email.trim();

        if (userRepository.existsByUsername(trimmedUsername)) {
            throw new IllegalArgumentException("Użytkownik o loginie '" + username + "' już istnieje.");
        }
        if (userRepository.existsByEmail(trimmedEmail)) {
            throw new IllegalArgumentException("Adres email '" + email + "' jest już zajęty.");
        }

        ResolvedRoleAssignment resolved = resolveRoleAssignment(appRoleId, roleStr);

        User user = User.builder()
                .username(trimmedUsername)
                .email(trimmedEmail)
                .password(passwordEncoder.encode(password))
                .role(resolved.systemRole())
                .appRoleId(resolved.appRoleId())
                .isActive(true)
                .aiDailyAnalysisLimit(aiDailyAnalysisLimit)
                .aiMonthlyTokenLimit(aiMonthlyTokenLimit)
                .build();

        return UserSummary.fromEntity(userRepository.save(user), resolved.appRoleName());
    }

    @Transactional
    public UserSummary updateUser(Long id, String email, String roleStr, Boolean isActive, String currentUsername) {
        return updateUser(id, email, roleStr, null, isActive, null, null, false, currentUsername);
    }

    @Transactional
    public UserSummary updateUser(
            Long id,
            String email,
            String roleStr,
            Boolean isActive,
            Integer aiDailyAnalysisLimit,
            Long aiMonthlyTokenLimit,
            boolean updateAiLimits,
            String currentUsername
    ) {
        return updateUser(id, email, roleStr, null, isActive, aiDailyAnalysisLimit, aiMonthlyTokenLimit, updateAiLimits, currentUsername);
    }

    @Transactional
    public UserSummary updateUser(
            Long id,
            String email,
            String roleStr,
            Long appRoleId,
            Boolean isActive,
            Integer aiDailyAnalysisLimit,
            Long aiMonthlyTokenLimit,
            boolean updateAiLimits,
            String currentUsername
    ) {
        if (updateAiLimits || aiDailyAnalysisLimit != null || aiMonthlyTokenLimit != null) {
            validateAiLimits(aiDailyAnalysisLimit, aiMonthlyTokenLimit);
        }

        User user = userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono użytkownika o ID: " + id));

        boolean isRootAdmin = "admin".equalsIgnoreCase(user.getUsername());
        boolean isSelf = currentUsername != null && currentUsername.equalsIgnoreCase(user.getUsername());

        if (email != null && !email.isBlank()) {
            user.setEmail(email.trim());
        }

        String resolvedRoleName = null;
        if (appRoleId != null) {
            ResolvedRoleAssignment resolved = resolveRoleAssignment(appRoleId, null);
            if ((isRootAdmin || isSelf) && resolved.systemRole() != Role.ROLE_ADMIN) {
                throw new IllegalArgumentException("Nie można odebrać roli Administrator głównemu ani własnemu kontu administratora.");
            }
            user.setRole(resolved.systemRole());
            user.setAppRoleId(resolved.appRoleId());
            resolvedRoleName = resolved.appRoleName();
        } else if (roleStr != null && !roleStr.isBlank()) {
            ResolvedRoleAssignment resolved = resolveRoleAssignment(null, roleStr);
            if ((isRootAdmin || isSelf) && resolved.systemRole() != Role.ROLE_ADMIN) {
                throw new IllegalArgumentException("Nie można odebrać uprawnień ROLE_ADMIN głównemu lub własnemu kontu administratora.");
            }
            user.setRole(resolved.systemRole());
            if (resolved.appRoleId() != null) {
                user.setAppRoleId(resolved.appRoleId());
                resolvedRoleName = resolved.appRoleName();
            }
        }

        if (isActive != null) {
            if ((isRootAdmin || isSelf) && !Boolean.TRUE.equals(isActive)) {
                throw new IllegalArgumentException("Nie można zablokować głównego ani własnego konta administratora.");
            }
            user.setIsActive(isActive);
        }
        if (updateAiLimits) {
            user.setAiDailyAnalysisLimit(aiDailyAnalysisLimit);
            user.setAiMonthlyTokenLimit(aiMonthlyTokenLimit);
        } else {
            if (aiDailyAnalysisLimit != null) {
                user.setAiDailyAnalysisLimit(aiDailyAnalysisLimit);
            }
            if (aiMonthlyTokenLimit != null) {
                user.setAiMonthlyTokenLimit(aiMonthlyTokenLimit);
            }
        }

        User saved = userRepository.save(user);
        if (resolvedRoleName == null && saved.getAppRoleId() != null && appRoleRepository != null) {
            resolvedRoleName = appRoleRepository.findById(saved.getAppRoleId())
                    .map(AppRole::getName)
                    .orElse(null);
        }
        return UserSummary.fromEntity(saved, resolvedRoleName);
    }

    private ResolvedRoleAssignment resolveRoleAssignment(Long appRoleId, String roleStr) {
        if (appRoleId != null && appRoleRepository != null) {
            AppRole appRole = appRoleRepository.findById(appRoleId)
                    .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono roli o ID: " + appRoleId));
            boolean isAdminAppRole = appRole.isSystem()
                    && PermissionService.ADMIN_ROLE_NAME.equalsIgnoreCase(appRole.getName());
            return new ResolvedRoleAssignment(
                    isAdminAppRole ? Role.ROLE_ADMIN : Role.ROLE_USER,
                    appRole.getId(),
                    appRole.getName()
            );
        }
        Role parsedRole = parseRole(roleStr);
        if (appRoleRepository != null) {
            String targetName = parsedRole == Role.ROLE_ADMIN
                    ? PermissionService.ADMIN_ROLE_NAME
                    : PermissionService.DEFAULT_USER_ROLE_NAME;
            AppRole fallback = appRoleRepository.findByNameIgnoreCase(targetName).orElse(null);
            if (fallback != null) {
                return new ResolvedRoleAssignment(parsedRole, fallback.getId(), fallback.getName());
            }
        }
        return new ResolvedRoleAssignment(parsedRole, null, null);
    }

    private void validateAiLimits(Integer dailyLimit, Long monthlyTokenLimit) {
        if (dailyLimit != null && dailyLimit < 0) {
            throw new IllegalArgumentException("Dzienny limit analiz AI nie może być ujemny.");
        }
        if (monthlyTokenLimit != null && monthlyTokenLimit < 0) {
            throw new IllegalArgumentException("Miesięczny limit tokenów AI nie może być ujemny.");
        }
    }

    @Transactional
    public void deleteUser(Long id, String currentUsername) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono użytkownika o ID: " + id));

        if ("admin".equalsIgnoreCase(user.getUsername())
                || (currentUsername != null && currentUsername.equalsIgnoreCase(user.getUsername()))) {
            throw new IllegalArgumentException("Nie można usunąć głównego ani własnego konta administratora.");
        }

        if (grantRepository != null) {
            grantRepository.deleteByTargetTypeAndTargetId(GrantTargetType.USER, id);
        }
        userRepository.deleteById(id);
    }

    public Role parseRole(String roleStr) {
        if (roleStr == null) return Role.ROLE_USER;
        try {
            String normalized = roleStr.startsWith("ROLE_") ? roleStr : "ROLE_" + roleStr;
            return Role.valueOf(normalized.toUpperCase());
        } catch (IllegalArgumentException e) {
            return Role.ROLE_USER;
        }
    }

    private record ResolvedRoleAssignment(Role systemRole, Long appRoleId, String appRoleName) {}

    public record UserSummary(
            Long id,
            String username,
            String email,
            String role,
            Long appRoleId,
            String appRoleName,
            Boolean isActive,
            Integer aiDailyAnalysisLimit,
            Long aiMonthlyTokenLimit
    ) {
        public static UserSummary fromEntity(User u) {
            return fromEntity(u, null);
        }

        public static UserSummary fromEntity(User u, String appRoleName) {
            String effectiveName = appRoleName != null
                    ? appRoleName
                    : (u.getRole() == Role.ROLE_ADMIN ? PermissionService.ADMIN_ROLE_NAME : PermissionService.DEFAULT_USER_ROLE_NAME);
            return new UserSummary(
                    u.getId(),
                    u.getUsername(),
                    u.getEmail(),
                    u.getRole().name(),
                    u.getAppRoleId(),
                    effectiveName,
                    u.getIsActive(),
                    u.getAiDailyAnalysisLimit(),
                    u.getAiMonthlyTokenLimit()
            );
        }
    }
}
