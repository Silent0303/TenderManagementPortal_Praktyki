package com.przetargi.java_backend.controller;

import com.przetargi.java_backend.dto.ApiEndpointDto;
import com.przetargi.java_backend.entity.User;
import com.przetargi.java_backend.entity.enums.ResourceAction;
import com.przetargi.java_backend.entity.enums.ResourceType;
import com.przetargi.java_backend.service.ApiEndpointService;
import com.przetargi.java_backend.service.CurrentUserService;
import com.przetargi.java_backend.service.PermissionService;
import com.przetargi.java_backend.service.TenderExecutionService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/search")
public class TenderSearchController {

    private final ApiEndpointService endpointService;
    private final TenderExecutionService executionService;
    private final CurrentUserService currentUserService;
    private final PermissionService permissionService;

    public TenderSearchController(
            ApiEndpointService endpointService,
            TenderExecutionService executionService,
            CurrentUserService currentUserService,
            PermissionService permissionService
    ) {
        this.endpointService = endpointService;
        this.executionService = executionService;
        this.currentUserService = currentUserService;
        this.permissionService = permissionService;
    }

    @GetMapping("/sources")
    public ResponseEntity<List<ApiEndpointDto>> getAvailableSources() {
        User user = currentUserService.requireCurrentUser();
        permissionService.requireAnyAction(user, ResourceType.ENDPOINT, ResourceAction.USE, ResourceAction.VIEW);
        List<ApiEndpointDto> all = endpointService.getAll();
        return ResponseEntity.ok(
                permissionService.filterAccessible(user, ResourceType.ENDPOINT, all, ApiEndpointDto::getId)
        );
    }

    @PostMapping("/run")
    public ResponseEntity<TenderExecutionService.ExecutionSummary> runSearch(
            @RequestBody SearchRunRequest request,
            Authentication auth
    ) {
        User user = (auth != null && auth.getName() != null)
                ? currentUserService.requireByUsername(auth.getName())
                : currentUserService.requireCurrentUser();

        permissionService.requireUseAndAccess(user, ResourceType.ENDPOINT, request.endpointIds());
        boolean usingQuery = Boolean.TRUE.equals(request.useCategoryQuery())
                && request.categoryQuery() != null
                && !request.categoryQuery().isBlank();
        if (usingQuery) {
            permissionService.requireAction(user, ResourceType.KEYWORD_CATEGORY, ResourceAction.USE);
            if (request.keywordCategoryIds() != null && !request.keywordCategoryIds().isEmpty()) {
                permissionService.requireUseAndAccess(user, ResourceType.KEYWORD_CATEGORY, request.keywordCategoryIds());
            }
        } else {
            permissionService.requireUseAndAccess(user, ResourceType.KEYWORD_CATEGORY, request.keywordCategoryIds());
        }

        String activeQuery = usingQuery ? request.categoryQuery() : null;
        return ResponseEntity.ok(executionService.executeSearch(
                request.endpointIds(),
                request.keywordCategoryIds(),
                request.matchMode(),
                request.categoryMatchModes(),
                activeQuery,
                "MANUAL",
                user.getId(),
                Boolean.TRUE.equals(request.abortOnEndpointError())
        ));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorMessage> handleIllegalArgument(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(new ErrorMessage(ex.getMessage()));
    }

    public record ErrorMessage(String message) {}

    public record SearchRunRequest(
            List<Long> endpointIds,
            List<Long> keywordCategoryIds,
            String matchMode,
            Map<Long, String> categoryMatchModes,
            String categoryQuery,
            Boolean useCategoryQuery,
            Boolean abortOnEndpointError
    ) {}
}
