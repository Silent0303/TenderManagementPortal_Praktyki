package com.przetargi.java_backend.controller;

import com.przetargi.java_backend.dto.UserPermissionsDto;
import com.przetargi.java_backend.entity.User;
import com.przetargi.java_backend.service.CurrentUserService;
import com.przetargi.java_backend.service.PermissionService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/permissions")
public class PermissionsController {

    private final CurrentUserService currentUserService;
    private final PermissionService permissionService;

    public PermissionsController(
            CurrentUserService currentUserService,
            PermissionService permissionService
    ) {
        this.currentUserService = currentUserService;
        this.permissionService = permissionService;
    }

    @GetMapping("/me")
    public ResponseEntity<UserPermissionsDto> getMyPermissions(Authentication authentication) {
        User user = (authentication != null && authentication.getName() != null)
                ? currentUserService.requireByUsername(authentication.getName())
                : currentUserService.requireCurrentUser();
        return ResponseEntity.ok(permissionService.buildUserPermissionsDto(user));
    }
}
