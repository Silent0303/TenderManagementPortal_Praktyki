package com.przetargi.java_backend.controller;

import com.przetargi.java_backend.dto.AiConfigDto;
import com.przetargi.java_backend.dto.AiConfigRequest;
import com.przetargi.java_backend.dto.AiModelOptionDto;
import com.przetargi.java_backend.dto.AiModelsFetchRequest;
import com.przetargi.java_backend.entity.User;
import com.przetargi.java_backend.entity.enums.ResourceAction;
import com.przetargi.java_backend.entity.enums.ResourceType;
import com.przetargi.java_backend.service.AiConfigService;
import com.przetargi.java_backend.service.CurrentUserService;
import com.przetargi.java_backend.service.PermissionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/ai-configs")
public class AiConfigController {

    private final AiConfigService service;
    private final CurrentUserService currentUserService;
    private final PermissionService permissionService;

    public AiConfigController(
            AiConfigService service,
            CurrentUserService currentUserService,
            PermissionService permissionService
    ) {
        this.service = service;
        this.currentUserService = currentUserService;
        this.permissionService = permissionService;
    }

    @GetMapping
    public List<AiConfigDto> listAll() {
        User user = currentUserService.requireCurrentUser();
        permissionService.requireAnyAction(
                user,
                ResourceType.AI_CONFIG,
                ResourceAction.VIEW,
                ResourceAction.USE,
                ResourceAction.CREATE,
                ResourceAction.EDIT,
                ResourceAction.DELETE
        );
        List<AiConfigDto> all = service.listAll();
        return permissionService.filterAccessible(user, ResourceType.AI_CONFIG, all, AiConfigDto::id);
    }

    @PostMapping
    public ResponseEntity<AiConfigDto> create(@RequestBody AiConfigRequest request) {
        User user = currentUserService.requireCurrentUser();
        permissionService.requireAction(user, ResourceType.AI_CONFIG, ResourceAction.CREATE);
        AiConfigDto saved = service.create(request);
        permissionService.grantCreatorAccess(user, ResourceType.AI_CONFIG, saved.id());
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PutMapping("/{id}")
    public AiConfigDto update(@PathVariable Long id, @RequestBody AiConfigRequest request) {
        User user = currentUserService.requireCurrentUser();
        permissionService.requireAction(user, ResourceType.AI_CONFIG, ResourceAction.EDIT);
        permissionService.requireResourceAccess(user, ResourceType.AI_CONFIG, id);
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        User user = currentUserService.requireCurrentUser();
        permissionService.requireAction(user, ResourceType.AI_CONFIG, ResourceAction.DELETE);
        permissionService.requireResourceAccess(user, ResourceType.AI_CONFIG, id);
        service.delete(id);
        permissionService.cleanupResourceGrants(ResourceType.AI_CONFIG, id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/fetch-models")
    public List<AiModelOptionDto> fetchModels(@RequestBody AiModelsFetchRequest request) {
        User user = currentUserService.requireCurrentUser();
        if (request != null && request.configId() != null) {
            permissionService.requireAnyAction(
                    user,
                    ResourceType.AI_CONFIG,
                    ResourceAction.USE,
                    ResourceAction.VIEW,
                    ResourceAction.EDIT
            );
            permissionService.requireResourceAccess(user, ResourceType.AI_CONFIG, request.configId());
        } else {
            permissionService.requireAnyAction(
                    user,
                    ResourceType.AI_CONFIG,
                    ResourceAction.CREATE,
                    ResourceAction.EDIT
            );
        }
        return service.fetchAvailableModels(request);
    }

    @ExceptionHandler({IllegalArgumentException.class, IllegalStateException.class})
    public ResponseEntity<ErrorMessage> handleError(RuntimeException ex) {
        return ResponseEntity.badRequest().body(new ErrorMessage(ex.getMessage()));
    }

    public record ErrorMessage(String message) {}
}
