package com.przetargi.java_backend.controller;

import com.przetargi.java_backend.dto.KeywordCategoryDto;
import com.przetargi.java_backend.entity.User;
import com.przetargi.java_backend.entity.enums.ResourceAction;
import com.przetargi.java_backend.entity.enums.ResourceType;
import com.przetargi.java_backend.service.CurrentUserService;
import com.przetargi.java_backend.service.KeywordCategoryService;
import com.przetargi.java_backend.service.PermissionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/keywords")
public class KeywordCategoryController {

    private final KeywordCategoryService keywordCategoryService;
    private final CurrentUserService currentUserService;
    private final PermissionService permissionService;

    public KeywordCategoryController(
            KeywordCategoryService keywordCategoryService,
            CurrentUserService currentUserService,
            PermissionService permissionService
    ) {
        this.keywordCategoryService = keywordCategoryService;
        this.currentUserService = currentUserService;
        this.permissionService = permissionService;
    }

    @GetMapping
    public ResponseEntity<List<KeywordCategoryDto>> getAll() {
        User user = currentUserService.requireCurrentUser();
        permissionService.requireAnyAction(
                user,
                ResourceType.KEYWORD_CATEGORY,
                ResourceAction.VIEW,
                ResourceAction.USE,
                ResourceAction.CREATE,
                ResourceAction.EDIT,
                ResourceAction.DELETE
        );
        List<KeywordCategoryDto> all = keywordCategoryService.getAll();
        return ResponseEntity.ok(
                permissionService.filterAccessible(user, ResourceType.KEYWORD_CATEGORY, all, KeywordCategoryDto::getId)
        );
    }

    @PostMapping
    public ResponseEntity<KeywordCategoryDto> create(@Valid @RequestBody KeywordCategoryDto dto) {
        User user = currentUserService.requireCurrentUser();
        permissionService.requireAction(user, ResourceType.KEYWORD_CATEGORY, ResourceAction.CREATE);
        KeywordCategoryDto saved = keywordCategoryService.create(dto);
        permissionService.grantCreatorAccess(user, ResourceType.KEYWORD_CATEGORY, saved.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PutMapping("/{id}")
    public ResponseEntity<KeywordCategoryDto> update(
            @PathVariable Long id,
            @Valid @RequestBody KeywordCategoryDto dto
    ) {
        User user = currentUserService.requireCurrentUser();
        permissionService.requireAction(user, ResourceType.KEYWORD_CATEGORY, ResourceAction.EDIT);
        permissionService.requireResourceAccess(user, ResourceType.KEYWORD_CATEGORY, id);
        return ResponseEntity.ok(keywordCategoryService.update(id, dto));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        User user = currentUserService.requireCurrentUser();
        permissionService.requireAction(user, ResourceType.KEYWORD_CATEGORY, ResourceAction.DELETE);
        permissionService.requireResourceAccess(user, ResourceType.KEYWORD_CATEGORY, id);
        keywordCategoryService.delete(id);
        permissionService.cleanupResourceGrants(ResourceType.KEYWORD_CATEGORY, id);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleError(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(new ErrorResponse(ex.getMessage()));
    }

    public record ErrorResponse(String message) {}
}
