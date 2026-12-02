package com.przetargi.java_backend.controller;

import com.przetargi.java_backend.dto.AiAnalysisDetailDto;
import com.przetargi.java_backend.dto.AiAnalysisObserveRequest;
import com.przetargi.java_backend.dto.AiAnalysisObserveResultDto;
import com.przetargi.java_backend.dto.AiAnalysisRunRequest;
import com.przetargi.java_backend.dto.AiAnalysisSummaryDto;
import com.przetargi.java_backend.dto.AiUsageStatusDto;
import com.przetargi.java_backend.dto.TenderResponseDto;
import com.przetargi.java_backend.exception.AiUsageLimitExceededException;
import com.przetargi.java_backend.service.AiAnalysisService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/ai-analysis")
public class AiAnalysisController {

    private final AiAnalysisService aiAnalysisService;

    public AiAnalysisController(AiAnalysisService aiAnalysisService) {
        this.aiAnalysisService = aiAnalysisService;
    }

    @GetMapping
    public ResponseEntity<List<AiAnalysisSummaryDto>> listAnalyses(Authentication auth) {
        return ResponseEntity.ok(aiAnalysisService.listAnalyses(auth != null ? auth.getName() : null));
    }

    @GetMapping("/usage")
    public ResponseEntity<AiUsageStatusDto> getUsageStatus(Authentication auth) {
        return ResponseEntity.ok(aiAnalysisService.getUsageStatus(auth != null ? auth.getName() : null));
    }

    @GetMapping("/{id}")
    public ResponseEntity<AiAnalysisDetailDto> getAnalysis(@PathVariable Long id, Authentication auth) {
        return ResponseEntity.ok(aiAnalysisService.getAnalysisDetail(id, auth != null ? auth.getName() : null));
    }

    @GetMapping("/runs/{runId}/preview")
    public ResponseEntity<AiAnalysisDetailDto.RunPreviewDto> previewRun(
            @PathVariable Long runId,
            Authentication auth
    ) {
        return ResponseEntity.ok(aiAnalysisService.previewRun(runId, auth != null ? auth.getName() : null));
    }

    @GetMapping("/{id}/tenders/{tenderId}")
    public ResponseEntity<TenderResponseDto> getTenderForAnalysis(
            @PathVariable Long id,
            @PathVariable Long tenderId,
            Authentication auth
    ) {
        return ResponseEntity.ok(aiAnalysisService.getTenderForAnalysis(
                id,
                tenderId,
                auth != null ? auth.getName() : null
        ));
    }

    @PostMapping("/run")
    public ResponseEntity<AiAnalysisDetailDto> runAnalysis(
            @RequestBody AiAnalysisRunRequest request,
            Authentication auth
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(aiAnalysisService.runAnalysis(request, auth != null ? auth.getName() : null));
    }

    @PostMapping("/{id}/observe")
    public ResponseEntity<AiAnalysisObserveResultDto> observeSelected(
            @PathVariable Long id,
            @RequestBody AiAnalysisObserveRequest request,
            Authentication auth
    ) {
        List<Long> ids = request != null ? request.tenderIds() : List.of();
        return ResponseEntity.ok(aiAnalysisService.observeSelected(
                id,
                ids,
                auth != null ? auth.getName() : null
        ));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteAnalysis(@PathVariable Long id, Authentication auth) {
        aiAnalysisService.deleteAnalysis(id, auth != null ? auth.getName() : null);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(AiUsageLimitExceededException.class)
    public ResponseEntity<ErrorMessage> handleUsageLimitExceeded(AiUsageLimitExceededException ex) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(new ErrorMessage(ex.getMessage()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorMessage> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ErrorMessage(ex.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorMessage> handleBadRequest(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(new ErrorMessage(ex.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ErrorMessage> handleUpstreamError(IllegalStateException ex) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(new ErrorMessage(ex.getMessage()));
    }

    public record ErrorMessage(String message) {}
}
