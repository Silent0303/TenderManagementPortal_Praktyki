package com.przetargi.java_backend.controller;

import com.przetargi.java_backend.dto.AppRoleDto;
import com.przetargi.java_backend.dto.AppRoleRequest;
import com.przetargi.java_backend.dto.ResourceGrantsDto;
import com.przetargi.java_backend.dto.ResourceGrantsUpdateRequest;
import com.przetargi.java_backend.entity.enums.ResourceType;
import com.przetargi.java_backend.service.RoleManagementService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/roles")
public class RoleManagementController {

    private final RoleManagementService roleManagementService;

    public RoleManagementController(RoleManagementService roleManagementService) {
        this.roleManagementService = roleManagementService;
    }

    @GetMapping
    public ResponseEntity<List<AppRoleDto>> listRoles() {
        return ResponseEntity.ok(roleManagementService.listRoles());
    }

    @PostMapping
    public ResponseEntity<AppRoleDto> createRole(@RequestBody AppRoleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(roleManagementService.createRole(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<AppRoleDto> updateRole(
            @PathVariable Long id,
            @RequestBody AppRoleRequest request
    ) {
        return ResponseEntity.ok(roleManagementService.updateRole(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteRole(@PathVariable Long id) {
        roleManagementService.deleteRole(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/resources-catalog")
    public ResponseEntity<RoleManagementService.ResourcesCatalogDto> getResourcesCatalog() {
        return ResponseEntity.ok(roleManagementService.getResourcesCatalog());
    }

    @GetMapping("/grants/{resourceType}")
    public ResponseEntity<Map<Long, RoleManagementService.ResourceGrantSummaryDto>> getGrantSummaries(
            @PathVariable String resourceType
    ) {
        return ResponseEntity.ok(roleManagementService.getGrantsSummaryByType(ResourceType.fromAny(resourceType)));
    }

    @GetMapping("/grants/{resourceType}/{resourceId}")
    public ResponseEntity<ResourceGrantsDto> getGrantsForResource(
            @PathVariable String resourceType,
            @PathVariable Long resourceId
    ) {
        return ResponseEntity.ok(
                roleManagementService.getGrantsForResource(ResourceType.fromAny(resourceType), resourceId)
        );
    }

    @PutMapping("/grants/{resourceType}/{resourceId}")
    public ResponseEntity<ResourceGrantsDto> updateGrantsForResource(
            @PathVariable String resourceType,
            @PathVariable Long resourceId,
            @RequestBody ResourceGrantsUpdateRequest request
    ) {
        return ResponseEntity.ok(
                roleManagementService.updateGrantsForResource(ResourceType.fromAny(resourceType), resourceId, request)
        );
    }
}
