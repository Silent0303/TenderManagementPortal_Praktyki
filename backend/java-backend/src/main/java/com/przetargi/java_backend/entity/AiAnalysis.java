package com.przetargi.java_backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;

@Entity
@Table(name = "ai_analyses")
public class AiAnalysis {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_user_id", nullable = false)
    private Long ownerUserId;

    @Column(name = "fetch_run_id")
    private Long fetchRunId;

    @Column(name = "ai_config_id")
    private Long aiConfigId;

    @Column(name = "model_name", nullable = false, length = 200)
    private String modelName;

    @Column(name = "mode", nullable = false, length = 40)
    private String mode = "TENDER_ANALYSIS";

    @Column(name = "user_prompt", nullable = false, columnDefinition = "TEXT")
    private String userPrompt;

    @Column(name = "result_markdown", columnDefinition = "TEXT")
    private String resultMarkdown;

    @Column(name = "recommendations_json", columnDefinition = "TEXT")
    private String recommendationsJson;

    @Column(name = "endpoint_stats_json", columnDefinition = "TEXT")
    private String endpointStatsJson;

    @Column(name = "endpoint_findings_json", columnDefinition = "TEXT")
    private String endpointFindingsJson;

    @Column(name = "usage_json", columnDefinition = "TEXT")
    private String usageJson;

    @Column(name = "input_tokens")
    private Integer inputTokens;

    @Column(name = "output_tokens")
    private Integer outputTokens;

    @Column(name = "thinking_tokens")
    private Integer thinkingTokens;

    @Column(name = "cached_tokens")
    private Integer cachedTokens;

    @Column(name = "total_tokens")
    private Integer totalTokens;

    @Column(name = "auto_observed_ids", columnDefinition = "TEXT")
    private String autoObservedIds;

    @Column(name = "analyzed_tenders_count", nullable = false)
    private Integer analyzedTendersCount = 0;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    public AiAnalysis() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getOwnerUserId() { return ownerUserId; }
    public void setOwnerUserId(Long ownerUserId) { this.ownerUserId = ownerUserId; }

    public Long getFetchRunId() { return fetchRunId; }
    public void setFetchRunId(Long fetchRunId) { this.fetchRunId = fetchRunId; }

    public Long getAiConfigId() { return aiConfigId; }
    public void setAiConfigId(Long aiConfigId) { this.aiConfigId = aiConfigId; }

    public String getModelName() { return modelName; }
    public void setModelName(String modelName) { this.modelName = modelName; }

    public String getMode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }

    public String getUserPrompt() { return userPrompt; }
    public void setUserPrompt(String userPrompt) { this.userPrompt = userPrompt; }

    public String getResultMarkdown() { return resultMarkdown; }
    public void setResultMarkdown(String resultMarkdown) { this.resultMarkdown = resultMarkdown; }

    public String getRecommendationsJson() { return recommendationsJson; }
    public void setRecommendationsJson(String recommendationsJson) { this.recommendationsJson = recommendationsJson; }

    public String getEndpointStatsJson() { return endpointStatsJson; }
    public void setEndpointStatsJson(String endpointStatsJson) { this.endpointStatsJson = endpointStatsJson; }

    public String getEndpointFindingsJson() { return endpointFindingsJson; }
    public void setEndpointFindingsJson(String endpointFindingsJson) { this.endpointFindingsJson = endpointFindingsJson; }

    public String getUsageJson() { return usageJson; }
    public void setUsageJson(String usageJson) { this.usageJson = usageJson; }

    public Integer getInputTokens() { return inputTokens; }
    public void setInputTokens(Integer inputTokens) { this.inputTokens = inputTokens; }

    public Integer getOutputTokens() { return outputTokens; }
    public void setOutputTokens(Integer outputTokens) { this.outputTokens = outputTokens; }

    public Integer getThinkingTokens() { return thinkingTokens; }
    public void setThinkingTokens(Integer thinkingTokens) { this.thinkingTokens = thinkingTokens; }

    public Integer getCachedTokens() { return cachedTokens; }
    public void setCachedTokens(Integer cachedTokens) { this.cachedTokens = cachedTokens; }

    public Integer getTotalTokens() { return totalTokens; }
    public void setTotalTokens(Integer totalTokens) { this.totalTokens = totalTokens; }

    public String getAutoObservedIds() { return autoObservedIds; }
    public void setAutoObservedIds(String autoObservedIds) { this.autoObservedIds = autoObservedIds; }

    public Integer getAnalyzedTendersCount() { return analyzedTendersCount; }
    public void setAnalyzedTendersCount(Integer analyzedTendersCount) { this.analyzedTendersCount = analyzedTendersCount; }

    public OffsetDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(OffsetDateTime createdAt) { this.createdAt = createdAt; }
}
