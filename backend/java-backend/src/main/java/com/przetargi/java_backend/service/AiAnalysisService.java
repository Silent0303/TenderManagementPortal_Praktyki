package com.przetargi.java_backend.service;

import com.przetargi.java_backend.dto.AiAnalysisDetailDto;
import com.przetargi.java_backend.dto.AiAnalysisObserveResultDto;
import com.przetargi.java_backend.dto.AiAnalysisRunRequest;
import com.przetargi.java_backend.dto.AiAnalysisSummaryDto;
import com.przetargi.java_backend.dto.AiUsageStatusDto;
import com.przetargi.java_backend.dto.TenderResponseDto;
import com.przetargi.java_backend.entity.AiAnalysis;
import com.przetargi.java_backend.entity.AiConfig;
import com.przetargi.java_backend.entity.FetchRun;
import com.przetargi.java_backend.entity.Tender;
import com.przetargi.java_backend.entity.TenderUpdate;
import com.przetargi.java_backend.entity.User;
import com.przetargi.java_backend.entity.UserTender;
import com.przetargi.java_backend.entity.enums.ResourceAction;
import com.przetargi.java_backend.entity.enums.ResourceType;
import com.przetargi.java_backend.entity.enums.TenderStatus;
import com.przetargi.java_backend.exception.AiUsageLimitExceededException;
import com.przetargi.java_backend.repository.AiAnalysisRepository;
import com.przetargi.java_backend.repository.AiConfigRepository;
import com.przetargi.java_backend.repository.FetchRunRepository;
import com.przetargi.java_backend.repository.TenderRepository;
import com.przetargi.java_backend.repository.TenderUpdateRepository;
import com.przetargi.java_backend.repository.UserTenderRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class AiAnalysisService {

    private static final int DEFAULT_MAX_TENDERS = 50;
    private static final int HARD_MAX_TENDERS = 150;
    private static final int DEFAULT_AUTO_OBSERVE_LIMIT = 5;
    private static final int HARD_AUTO_OBSERVE_LIMIT = 20;
    private static final Pattern HTTP_URL_PATTERN = Pattern.compile("https?://[^\\s\"'<>]+", Pattern.CASE_INSENSITIVE);

    private final AiAnalysisRepository analysisRepository;
    private final FetchRunRepository fetchRunRepository;
    private final AiConfigRepository aiConfigRepository;
    private final TenderRepository tenderRepository;
    private final UserTenderRepository userTenderRepository;
    private final TenderUpdateRepository tenderUpdateRepository;
    private final CurrentUserService currentUserService;
    private final TenderDateService dateService;
    private final ObjectMapper objectMapper;
    private final PermissionService permissionService;
    private final HttpClient httpClient;

    @Value("${app.worker.url:${SCRAPER_SERVICE_URL:http://ingestion-worker:8000}}")
    private String workerBaseUrl;

    @Value("${app.internal-api-key}")
    private String internalApiKey;

    @Autowired
    public AiAnalysisService(
            AiAnalysisRepository analysisRepository,
            FetchRunRepository fetchRunRepository,
            AiConfigRepository aiConfigRepository,
            TenderRepository tenderRepository,
            UserTenderRepository userTenderRepository,
            TenderUpdateRepository tenderUpdateRepository,
            CurrentUserService currentUserService,
            TenderDateService dateService,
            ObjectMapper objectMapper,
            PermissionService permissionService
    ) {
        this.analysisRepository = analysisRepository;
        this.fetchRunRepository = fetchRunRepository;
        this.aiConfigRepository = aiConfigRepository;
        this.tenderRepository = tenderRepository;
        this.userTenderRepository = userTenderRepository;
        this.tenderUpdateRepository = tenderUpdateRepository;
        this.currentUserService = currentUserService;
        this.dateService = dateService;
        this.objectMapper = objectMapper;
        this.permissionService = permissionService;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();
    }

    public AiAnalysisService(
            AiAnalysisRepository analysisRepository,
            FetchRunRepository fetchRunRepository,
            AiConfigRepository aiConfigRepository,
            TenderRepository tenderRepository,
            UserTenderRepository userTenderRepository,
            TenderUpdateRepository tenderUpdateRepository,
            CurrentUserService currentUserService,
            TenderDateService dateService,
            ObjectMapper objectMapper
    ) {
        this(analysisRepository, fetchRunRepository, aiConfigRepository, tenderRepository,
                userTenderRepository, tenderUpdateRepository, currentUserService, dateService, objectMapper, null);
    }

    @Transactional(readOnly = true)
    public List<AiAnalysisSummaryDto> listAnalyses(String username) {
        Long userId = resolveUserId(username);
        List<AiAnalysis> list = analysisRepository.findByOwnerUserIdOrderByCreatedAtDesc(userId);
        if (list.isEmpty()) {
            return List.of();
        }

        Set<Long> runIds = list.stream().map(AiAnalysis::getFetchRunId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> cfgIds = list.stream().map(AiAnalysis::getAiConfigId).filter(Objects::nonNull).collect(Collectors.toSet());

        Map<Long, FetchRun> runsById = runIds.isEmpty() ? Map.of() : fetchRunRepository.findAllById(runIds).stream()
                .collect(Collectors.toMap(FetchRun::getId, Function.identity()));
        Map<Long, AiConfig> cfgsById = cfgIds.isEmpty() ? Map.of() : aiConfigRepository.findAllById(cfgIds).stream()
                .collect(Collectors.toMap(AiConfig::getId, Function.identity()));

        return list.stream().map(a -> {
            FetchRun run = a.getFetchRunId() != null ? runsById.get(a.getFetchRunId()) : null;
            AiConfig cfg = a.getAiConfigId() != null ? cfgsById.get(a.getAiConfigId()) : null;
            AiAnalysisDetailDto.UsageInfo usage = resolveUsage(a);
            return new AiAnalysisSummaryDto(
                    a.getId(),
                    a.getFetchRunId(),
                    run != null ? run.getUserSeqNo() : null,
                    run != null ? formatRunLabel(run) : null,
                    a.getAiConfigId(),
                    cfg != null ? cfg.getName() : null,
                    a.getModelName(),
                    a.getMode(),
                    a.getUserPrompt(),
                    a.getAnalyzedTendersCount(),
                    countJsonArray(a.getRecommendationsJson()),
                    parseIdCsv(a.getAutoObservedIds()).size(),
                    usage != null ? usage.inputTokens() : null,
                    usage != null ? usage.outputTokens() : null,
                    usage != null ? usage.thinkingTokens() : null,
                    usage != null ? usage.cachedTokens() : null,
                    usage != null ? usage.totalTokens() : null,
                    a.getCreatedAt()
            );
        }).toList();
    }

    @Transactional(readOnly = true)
    public AiUsageStatusDto getUsageStatus(String username) {
        User user = resolveUser(username);
        Long userId = user.getId();
        ZonedDateTime nowPl = dateService.nowPolandZoned();
        OffsetDateTime startOfToday = nowPl.toLocalDate().atStartOfDay(nowPl.getZone()).toOffsetDateTime();
        OffsetDateTime startOfMonth = nowPl.toLocalDate().withDayOfMonth(1).atStartOfDay(nowPl.getZone()).toOffsetDateTime();

        long dailyUsed = analysisRepository.countByOwnerUserIdAndCreatedAtGreaterThanEqual(userId, startOfToday);
        long monthlyUserTokens = analysisRepository.sumMonthlyTokensByOwner(userId, startOfMonth);

        Map<Long, Long> monthlyTokensByConfig = new HashMap<>();
        for (Object[] row : analysisRepository.sumMonthlyTokensGroupedByConfig(startOfMonth)) {
            if (row[0] instanceof Number cfgId && row[1] instanceof Number sumVal) {
                monthlyTokensByConfig.put(cfgId.longValue(), sumVal.longValue());
            }
        }

        List<AiConfig> allConfigs = aiConfigRepository.findAllByOrderByIdAsc();
        List<AiConfig> visibleConfigs = permissionService != null
                ? permissionService.filterAccessible(user, ResourceType.AI_CONFIG, allConfigs, AiConfig::getId)
                : allConfigs;

        List<AiUsageStatusDto.ConfigLimitItem> configLimits = visibleConfigs.stream()
                .map(cfg -> new AiUsageStatusDto.ConfigLimitItem(
                        cfg.getId(),
                        cfg.getName(),
                        monthlyTokensByConfig.getOrDefault(cfg.getId(), 0L),
                        cfg.getMonthlyTokenLimit()
                ))
                .toList();

        return new AiUsageStatusDto(
                dailyUsed,
                user.getAiDailyAnalysisLimit(),
                monthlyUserTokens,
                user.getAiMonthlyTokenLimit(),
                configLimits
        );
    }

    @Transactional(readOnly = true)
    public AiAnalysisDetailDto getAnalysisDetail(Long id, String username) {
        Long userId = resolveUserId(username);
        AiAnalysis analysis = requireOwnedAnalysis(id, userId);
        return toDetailDto(analysis, userId);
    }

    @Transactional(readOnly = true)
    public AiAnalysisDetailDto.RunPreviewDto previewRun(Long runId, String username) {
        Long userId = resolveUserId(username);
        FetchRun run = requireAccessibleRun(runId, userId);
        List<Tender> tenders = run.getTenders() != null ? run.getTenders() : List.of();
        Map<Long, UserTender> utMap = loadUserTendersMap(userId, tenders);

        Set<String> sources = new LinkedHashSet<>();
        Set<String> statuses = new LinkedHashSet<>();
        long totalChars = 0;

        for (Tender t : tenders) {
            String src = extractSource(t.getDescription());
            if (src != null) sources.add(src);
            UserTender ut = utMap.get(t.getId());
            TenderStatus status = (ut != null && ut.getStatus() != null) ? ut.getStatus() : TenderStatus.NEW;
            statuses.add(status.name());
            int descLen = t.getDescription() != null ? Math.min(t.getDescription().length(), 1600) : 0;
            int titleLen = t.getTitle() != null ? t.getTitle().length() : 0;
            totalChars += titleLen + descLen + 120;
        }

        int cappedChars = (int) Math.min(totalChars, 75000L);
        int estimatedTokens = Math.max(250, (cappedChars / 4) + 600);

        return new AiAnalysisDetailDto.RunPreviewDto(
                run.getId(),
                run.getUserSeqNo(),
                run.getSourceType(),
                tenders.size(),
                new ArrayList<>(sources),
                new ArrayList<>(statuses),
                estimatedTokens
        );
    }

    @Transactional(readOnly = true)
    public TenderResponseDto getTenderForAnalysis(Long analysisId, Long tenderId, String username) {
        Long userId = resolveUserId(username);
        AiAnalysis analysis = requireOwnedAnalysis(analysisId, userId);

        Optional<UserTender> utOpt = userTenderRepository.findByUserIdAndTenderId(userId, tenderId);
        if (utOpt.isPresent()) {
            return TenderResponseDto.fromUserTender(utOpt.get());
        }

        // Przetarg mógł pochodzić z raportu udostępnionego użytkownikowi
        if (analysis.getFetchRunId() != null) {
            FetchRun run = fetchRunRepository.findById(analysis.getFetchRunId()).orElse(null);
            if (run != null && run.getTenders() != null) {
                for (Tender t : run.getTenders()) {
                    if (Objects.equals(t.getId(), tenderId)) {
                        return TenderResponseDto.fromCatalogForRecipient(t);
                    }
                }
            }
        }

        // Lub był bezpośrednio wymieniony w rekomendacjach tej analizy
        boolean inRecs = parseRawRecommendations(analysis.getRecommendationsJson()).stream()
                .anyMatch(r -> Objects.equals(r.tenderId(), tenderId));
        if (inRecs) {
            Tender tender = tenderRepository.findById(tenderId)
                    .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono przetargu o ID: " + tenderId));
            return TenderResponseDto.fromCatalogForRecipient(tender);
        }

        throw new AccessDeniedException("Brak dostępu do wskazanego przetargu.");
    }

    @Transactional
    public AiAnalysisDetailDto runAnalysis(AiAnalysisRunRequest req, String username) {
        if (req == null) {
            throw new IllegalArgumentException("Brak danych żądania analizy AI.");
        }
        User currentUser = resolveUser(username);
        Long userId = currentUser.getId();

        if (req.fetchRunId() == null) {
            throw new IllegalArgumentException("Wybierz raport do analizy.");
        }
        if (req.aiConfigId() == null) {
            throw new IllegalArgumentException("Wybierz konfigurację AI.");
        }
        if (req.userPrompt() == null || req.userPrompt().isBlank()) {
            throw new IllegalArgumentException("Wpisz pytanie lub wybierz gotowy preset analizy.");
        }

        FetchRun run = requireAccessibleRun(req.fetchRunId(), userId);
        if (permissionService != null) {
            permissionService.requireAction(currentUser, ResourceType.AI_CONFIG, ResourceAction.USE);
            permissionService.requireResourceAccess(currentUser, ResourceType.AI_CONFIG, req.aiConfigId());
        }
        AiConfig aiConfig = aiConfigRepository.findById(req.aiConfigId())
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono konfiguracji AI o ID: " + req.aiConfigId()));
        if (!aiConfig.isActive()) {
            throw new IllegalArgumentException("Wybrana konfiguracja AI jest nieaktywna.");
        }

        // TWARDE EGZEKWOWANIE LIMITÓW ZUŻYCIA (przed wysłaniem żądania do workera / API dostawcy)
        enforceUsageLimits(currentUser, aiConfig);

        String modelName = (req.modelName() != null && !req.modelName().isBlank())
                ? req.modelName().trim()
                : (aiConfig.getDefaultModel() != null ? aiConfig.getDefaultModel().trim() : "");
        if (modelName.isBlank()) {
            throw new IllegalArgumentException("Wybierz model AI do uruchomienia analizy.");
        }

        String mode = "ENDPOINT_AUDIT".equalsIgnoreCase(req.mode()) ? "ENDPOINT_AUDIT" : "TENDER_ANALYSIS";
        int maxTenders = req.maxTenders() != null
                ? Math.max(1, Math.min(HARD_MAX_TENDERS, req.maxTenders()))
                : DEFAULT_MAX_TENDERS;

        List<Tender> runTenders = run.getTenders() != null ? run.getTenders() : List.of();
        if (runTenders.isEmpty()) {
            throw new IllegalArgumentException("Wybrany raport nie zawiera żadnych przetargów do analizy.");
        }

        Map<Long, UserTender> utMap = loadUserTendersMap(userId, runTenders);
        String statusFilter = req.statusFilter() != null ? req.statusFilter().trim().toUpperCase(Locale.ROOT) : "";
        String sourceFilter = req.sourceFilter() != null ? req.sourceFilter().trim().toLowerCase(Locale.ROOT) : "";

        // Przygotowanie i filtrowanie przetargów (TOP N po score użytkownika)
        record CandidateTender(Tender tender, UserTender userTender, int effectiveScore, TenderStatus effectiveStatus, String source) {}
        List<CandidateTender> candidates = new ArrayList<>();
        Set<Long> seenTenderIds = new LinkedHashSet<>();

        for (Tender t : runTenders) {
            if (t == null || t.getId() == null || !seenTenderIds.add(t.getId())) {
                continue;
            }
            UserTender ut = utMap.get(t.getId());
            int score = (ut != null && ut.getScore() != null)
                    ? ut.getScore()
                    : (t.getScore() != null ? t.getScore() : 0);
            TenderStatus status = (ut != null && ut.getStatus() != null)
                    ? ut.getStatus()
                    : TenderStatus.NEW;
            String source = extractSource(t.getDescription());
            if (source == null || source.isBlank()) {
                source = "Nieznane źródło";
            }

            if (!statusFilter.isEmpty() && !"ALL".equals(statusFilter) && !status.name().equals(statusFilter)) {
                continue;
            }
            if (!sourceFilter.isEmpty() && !source.toLowerCase(Locale.ROOT).equals(sourceFilter)) {
                continue;
            }
            candidates.add(new CandidateTender(t, ut, score, status, source));
        }

        candidates.sort(Comparator.comparingInt(CandidateTender::effectiveScore).reversed()
                .thenComparing(c -> c.tender().getId()));

        if (candidates.size() > maxTenders) {
            candidates = candidates.subList(0, maxTenders);
        }

        if (candidates.isEmpty()) {
            throw new IllegalArgumentException("Żaden przetarg w wybranym raporcie nie spełnia ustawionych filtrów.");
        }

        Set<Long> sentTenderIds = new LinkedHashSet<>();
        Map<Long, Tender> sentTendersById = new HashMap<>();
        List<Map<String, Object>> workerTenders = new ArrayList<>();

        for (CandidateTender c : candidates) {
            Tender t = c.tender();
            UserTender ut = c.userTender();
            sentTenderIds.add(t.getId());
            sentTendersById.put(t.getId(), t);

            String rawDesc = t.getDescription() != null ? t.getDescription() : "";
            String cleanDesc = TenderResponseDto.stripBreakdownLine(rawDesc);
            String matchedCats = (ut != null && ut.getScoreBreakdown() != null && !ut.getScoreBreakdown().isBlank())
                    ? stripBreakdownPrefix(ut.getScoreBreakdown())
                    : extractBreakdownFromDesc(rawDesc);
            String organization = extractFieldFromDescription(rawDesc,
                    List.of("zamawiający:", "zamawiajacy:", "organizator:", "instytucja:", "nabywca:"));
            String deadlineStr = t.getSubmissionDeadline() != null
                    ? dateService.formatPolandDateTime(t.getSubmissionDeadline())
                    : null;

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("tender_id", t.getId());
            item.put("external_id", t.getExternalId() != null ? t.getExternalId() : "");
            item.put("title", t.getTitle() != null ? t.getTitle() : "");
            item.put("description", cleanDesc);
            item.put("organization", organization);
            item.put("source", c.source());
            item.put("deadline", deadlineStr);
            item.put("score", c.effectiveScore());
            item.put("status", c.effectiveStatus().name());
            item.put("matched_categories", matchedCats);
            workerTenders.add(item);
        }

        Map<String, Object> aiCfgPayload = new LinkedHashMap<>();
        aiCfgPayload.put("provider", aiConfig.getProvider());
        aiCfgPayload.put("base_url", aiConfig.getBaseUrl());
        aiCfgPayload.put("api_key", aiConfig.getApiKey() != null ? aiConfig.getApiKey() : "");
        aiCfgPayload.put("model", modelName);

        Map<String, Object> requestBody = new LinkedHashMap<>();
        requestBody.put("tenders", workerTenders);
        requestBody.put("ai_config", aiCfgPayload);
        requestBody.put("mode", mode);
        requestBody.put("user_prompt", req.userPrompt().trim());
        requestBody.put("max_recommendations", 15);

        JsonNode workerResp = callWorkerAnalyze(requestBody);

        String summaryMarkdown = workerResp.path("summary_markdown").asString("").trim();
        if (summaryMarkdown.isBlank()) {
            summaryMarkdown = "Model AI nie zwrócił treści analizy.";
        }

        // TWARDA WALIDACJA ANTY-HALUCYNACYJNA: akceptuj WYŁĄCZNIE tender_id wysłane w tym raporcie
        List<RawRecommendation> validatedRecs = new ArrayList<>();
        Set<Long> recSeenIds = new LinkedHashSet<>();
        JsonNode recsNode = workerResp.path("recommended_to_observe");
        if (recsNode.isArray()) {
            for (JsonNode n : recsNode) {
                long tid = n.path("tender_id").asLong(-1L);
                if (tid <= 0 || !sentTenderIds.contains(tid) || !recSeenIds.add(tid)) {
                    continue;
                }
                String conf = n.path("confidence").asString("MEDIUM").trim().toUpperCase(Locale.ROOT);
                if (!Set.of("HIGH", "MEDIUM", "LOW").contains(conf)) {
                    conf = "MEDIUM";
                }
                String reason = n.path("reason").asString("").trim();
                validatedRecs.add(new RawRecommendation(tid, conf, reason));
            }
        }

        // TRYB HYBRYDOWY — Krok automatyczny (opt-in, tylko confidence == HIGH, limit, bez nadpisywania DISCARDED)
        OffsetDateTime nowPl = dateService.nowPoland();
        List<Long> autoObservedIds = new ArrayList<>();
        if (Boolean.TRUE.equals(req.autoObserve()) && !validatedRecs.isEmpty()) {
            int autoLimit = req.autoObserveLimit() != null
                    ? Math.max(1, Math.min(HARD_AUTO_OBSERVE_LIMIT, req.autoObserveLimit()))
                    : DEFAULT_AUTO_OBSERVE_LIMIT;

            for (RawRecommendation rec : validatedRecs) {
                if (autoObservedIds.size() >= autoLimit) {
                    break;
                }
                if (!"HIGH".equals(rec.confidence())) {
                    continue;
                }
                Tender tender = sentTendersById.get(rec.tenderId());
                if (tender == null) {
                    continue;
                }
                UserTender ut = utMap.get(rec.tenderId());
                if (ut != null) {
                    // Automatycznie przełączamy WYŁĄCZNIE status NEW (nigdy nie nadpisujemy INTERESTED ani ewentualnych odrzuconych)
                    if (ut.getStatus() != TenderStatus.NEW) {
                        continue;
                    }
                    ut.setStatus(TenderStatus.INTERESTED);
                    ut.setLastReadUpdateVersion(getMaxUpdateVersion(tender.getId()));
                    ut.setHasUnreadUpdate(false);
                    ut.setUpdatedAt(nowPl);
                    userTenderRepository.save(ut);
                    autoObservedIds.add(tender.getId());
                } else {
                    UserTender created = createObservedUserTender(userId, tender, nowPl);
                    utMap.put(tender.getId(), created);
                    autoObservedIds.add(tender.getId());
                }
            }
        }

        String usageJsonStr = workerResp.has("usage") && !workerResp.path("usage").isNull()
                ? workerResp.path("usage").toString()
                : null;
        AiAnalysisDetailDto.UsageInfo parsedUsage = parseUsageJson(usageJsonStr);

        AiAnalysis entity = new AiAnalysis();
        entity.setOwnerUserId(userId);
        entity.setFetchRunId(run.getId());
        entity.setAiConfigId(aiConfig.getId());
        entity.setModelName(modelName);
        entity.setMode(mode);
        entity.setUserPrompt(req.userPrompt().trim());
        entity.setResultMarkdown(summaryMarkdown);
        entity.setRecommendationsJson(objectMapper.writeValueAsString(validatedRecs));
        entity.setEndpointStatsJson(workerResp.has("endpoint_stats") ? workerResp.path("endpoint_stats").toString() : "[]");
        entity.setEndpointFindingsJson(workerResp.has("endpoint_findings") ? workerResp.path("endpoint_findings").toString() : "[]");
        entity.setUsageJson(usageJsonStr);
        if (parsedUsage != null) {
            entity.setInputTokens(parsedUsage.inputTokens());
            entity.setOutputTokens(parsedUsage.outputTokens());
            entity.setThinkingTokens(parsedUsage.thinkingTokens());
            entity.setCachedTokens(parsedUsage.cachedTokens());
            entity.setTotalTokens(parsedUsage.totalTokens());
        }
        entity.setAutoObservedIds(autoObservedIds.stream().map(String::valueOf).collect(Collectors.joining(",")));
        entity.setAnalyzedTendersCount(candidates.size());
        entity.setCreatedAt(nowPl);

        AiAnalysis saved = analysisRepository.save(entity);
        return toDetailDto(saved, userId);
    }

    @Transactional
    public AiAnalysisObserveResultDto observeSelected(Long analysisId, List<Long> tenderIds, String username) {
        Long userId = resolveUserId(username);
        AiAnalysis analysis = requireOwnedAnalysis(analysisId, userId);

        if (tenderIds == null || tenderIds.isEmpty()) {
            throw new IllegalArgumentException("Zaznacz przynajmniej jeden przetarg do dodania do obserwowanych.");
        }

        List<Long> uniqueIds = tenderIds.stream().filter(Objects::nonNull).distinct().toList();
        Set<Long> allowedIds = new LinkedHashSet<>();
        parseRawRecommendations(analysis.getRecommendationsJson()).forEach(r -> allowedIds.add(r.tenderId()));
        if (analysis.getFetchRunId() != null) {
            fetchRunRepository.findById(analysis.getFetchRunId()).ifPresent(run -> {
                if (run.getTenders() != null) {
                    run.getTenders().forEach(t -> allowedIds.add(t.getId()));
                }
            });
        }

        Map<Long, UserTender> existingUtMap = userTenderRepository.findByUserIdAndTenderIdIn(userId, uniqueIds).stream()
                .collect(Collectors.toMap(ut -> ut.getTender().getId(), Function.identity()));
        Map<Long, Tender> tendersById = tenderRepository.findAllById(uniqueIds).stream()
                .collect(Collectors.toMap(Tender::getId, Function.identity()));

        OffsetDateTime nowPl = dateService.nowPoland();
        int addedCount = 0;
        int alreadyObservedCount = 0;
        int skippedCount = 0;

        for (Long tid : uniqueIds) {
            Tender tender = tendersById.get(tid);
            if (tender == null || (!allowedIds.contains(tid) && !existingUtMap.containsKey(tid))) {
                skippedCount++;
                continue;
            }
            UserTender ut = existingUtMap.get(tid);
            if (ut != null) {
                if (ut.getStatus() == TenderStatus.INTERESTED) {
                    alreadyObservedCount++;
                    continue;
                }
                ut.setStatus(TenderStatus.INTERESTED);
                ut.setLastReadUpdateVersion(getMaxUpdateVersion(tid));
                ut.setHasUnreadUpdate(false);
                ut.setUpdatedAt(nowPl);
                userTenderRepository.save(ut);
                addedCount++;
            } else {
                createObservedUserTender(userId, tender, nowPl);
                addedCount++;
            }
        }

        String msg;
        if (addedCount > 0 && alreadyObservedCount > 0) {
            msg = "Dodano " + addedCount + " przetarg(ów) do Obserwowanych (" + alreadyObservedCount + " było już obserwowanych).";
        } else if (addedCount > 0) {
            msg = "Dodano " + addedCount + " przetarg(ów) do Obserwowanych.";
        } else if (alreadyObservedCount > 0) {
            msg = "Wszystkie wybrane przetargi są już w Obserwowanych.";
        } else {
            msg = "Nie dodano żadnych przetargów.";
        }

        return new AiAnalysisObserveResultDto(addedCount, alreadyObservedCount, skippedCount, msg);
    }

    @Transactional
    public void deleteAnalysis(Long id, String username) {
        Long userId = resolveUserId(username);
        AiAnalysis analysis = requireOwnedAnalysis(id, userId);
        analysisRepository.deleteById(analysis.getId());
    }

    // --- Pomocnicze ---

    private JsonNode callWorkerAnalyze(Map<String, Object> body) {
        String baseUrl = workerBaseUrl.replaceAll("/+$", "");
        String jsonPayload = objectMapper.writeValueAsString(body);

        HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/internal/ai/analyze"))
                .timeout(Duration.ofSeconds(180))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonPayload));

        if (internalApiKey != null && !internalApiKey.isBlank()) {
            reqBuilder.header("X-API-KEY", internalApiKey);
        }

        try {
            HttpResponse<String> resp = httpClient.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new IllegalStateException(extractWorkerError(resp.statusCode(), resp.body()));
            }
            return objectMapper.readTree(resp.body());
        } catch (IllegalStateException | IllegalArgumentException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Przerwano oczekiwanie na analizę AI.", e);
        } catch (Exception e) {
            throw new IllegalStateException("Nie udało się połączyć z modułem analizy AI (worker): " + e.getMessage(), e);
        }
    }

    private String extractWorkerError(int statusCode, String body) {
        if (body != null && !body.isBlank()) {
            try {
                JsonNode root = objectMapper.readTree(body);
                String detail = root.path("detail").asString("");
                if (!detail.isBlank()) return detail;
                String msg = root.path("message").asString("");
                if (!msg.isBlank()) return msg;
            } catch (Exception ignored) {
            }
        }
        return "Błąd modułu analizy AI (HTTP " + statusCode + ").";
    }

    private AiAnalysisDetailDto toDetailDto(AiAnalysis analysis, Long userId) {
        FetchRun run = analysis.getFetchRunId() != null
                ? fetchRunRepository.findById(analysis.getFetchRunId()).orElse(null)
                : null;
        AiConfig cfg = analysis.getAiConfigId() != null
                ? aiConfigRepository.findById(analysis.getAiConfigId()).orElse(null)
                : null;

        List<RawRecommendation> rawRecs = parseRawRecommendations(analysis.getRecommendationsJson());
        Set<Long> autoObservedSet = new LinkedHashSet<>(parseIdCsv(analysis.getAutoObservedIds()));

        List<Long> recTenderIds = rawRecs.stream().map(RawRecommendation::tenderId).distinct().toList();
        Map<Long, Tender> tendersById = recTenderIds.isEmpty() ? Map.of() : tenderRepository.findAllById(recTenderIds).stream()
                .collect(Collectors.toMap(Tender::getId, Function.identity()));
        Map<Long, UserTender> utByTenderId = recTenderIds.isEmpty() ? Map.of()
                : userTenderRepository.findByUserIdAndTenderIdIn(userId, recTenderIds).stream()
                        .collect(Collectors.toMap(ut -> ut.getTender().getId(), Function.identity()));

        List<AiAnalysisDetailDto.RecommendationItem> enrichedRecs = new ArrayList<>();
        for (RawRecommendation r : rawRecs) {
            Tender t = tendersById.get(r.tenderId());
            UserTender ut = utByTenderId.get(r.tenderId());
            String currentStatus = (ut != null && ut.getStatus() != null) ? ut.getStatus().name() : "NEW";
            Integer score = (ut != null && ut.getScore() != null)
                    ? ut.getScore()
                    : (t != null && t.getScore() != null ? t.getScore() : 0);
            enrichedRecs.add(new AiAnalysisDetailDto.RecommendationItem(
                    r.tenderId(),
                    t != null ? t.getExternalId() : "",
                    t != null ? t.getTitle() : ("Przetarg #" + r.tenderId()),
                    score,
                    t != null ? extractSource(t.getDescription()) : null,
                    t != null ? extractSourceUrl(t.getDescription()) : null,
                    t != null ? t.getSubmissionDeadline() : null,
                    r.confidence(),
                    r.reason(),
                    currentStatus,
                    autoObservedSet.contains(r.tenderId())
            ));
        }

        List<AiAnalysisDetailDto.EndpointStatItem> stats = parseEndpointStats(analysis.getEndpointStatsJson());
        List<AiAnalysisDetailDto.EndpointFindingItem> findings = parseEndpointFindings(analysis.getEndpointFindingsJson());
        AiAnalysisDetailDto.UsageInfo usage = resolveUsage(analysis);

        return new AiAnalysisDetailDto(
                analysis.getId(),
                analysis.getFetchRunId(),
                run != null ? run.getUserSeqNo() : null,
                run != null ? formatRunLabel(run) : null,
                analysis.getAiConfigId(),
                cfg != null ? cfg.getName() : null,
                analysis.getModelName(),
                analysis.getMode(),
                analysis.getUserPrompt(),
                analysis.getResultMarkdown(),
                enrichedRecs,
                stats,
                findings,
                usage,
                new ArrayList<>(autoObservedSet),
                analysis.getAnalyzedTendersCount(),
                analysis.getCreatedAt()
        );
    }

    private UserTender createObservedUserTender(Long userId, Tender tender, OffsetDateTime nowPl) {
        UserTender ut = new UserTender();
        ut.setUserId(userId);
        ut.setTender(tender);
        ut.setStatus(TenderStatus.INTERESTED);
        ut.setScore(tender.getScore() != null ? tender.getScore() : 0);
        String breakdown = extractBreakdownFromDesc(tender.getDescription());
        ut.setScoreBreakdown(breakdown != null && !breakdown.isBlank() ? "Punktacja kategorii: " + breakdown : null);
        ut.setHasUnreadUpdate(false);
        ut.setLastReadUpdateVersion(getMaxUpdateVersion(tender.getId()));
        ut.setCreatedAt(nowPl);
        ut.setUpdatedAt(nowPl);
        return userTenderRepository.save(ut);
    }

    private int getMaxUpdateVersion(Long tenderId) {
        List<TenderUpdate> updates = tenderUpdateRepository.findByTenderIdOrderByVersionNumberDesc(tenderId);
        if (updates.isEmpty() || updates.get(0).getVersionNumber() == null) {
            return 0;
        }
        return updates.get(0).getVersionNumber();
    }

    private Map<Long, UserTender> loadUserTendersMap(Long userId, List<Tender> tenders) {
        if (tenders == null || tenders.isEmpty()) {
            return new HashMap<>();
        }
        List<Long> ids = tenders.stream().map(Tender::getId).filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return new HashMap<>();
        }
        Map<Long, UserTender> map = new HashMap<>();
        for (UserTender ut : userTenderRepository.findByUserIdAndTenderIdIn(userId, ids)) {
            if (ut.getTender() != null && ut.getTender().getId() != null) {
                map.put(ut.getTender().getId(), ut);
            }
        }
        return map;
    }

    private FetchRun requireAccessibleRun(Long runId, Long userId) {
        FetchRun run = fetchRunRepository.findById(runId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono raportu o ID: " + runId));
        boolean allowed = userId.equals(run.getOwnerUserId()) || userId.equals(run.getTargetUserId());
        if (!allowed) {
            throw new AccessDeniedException("Brak dostępu do wybranego raportu.");
        }
        return run;
    }

    private AiAnalysis requireOwnedAnalysis(Long id, Long userId) {
        return analysisRepository.findByIdAndOwnerUserId(id, userId)
                .orElseThrow(() -> new AccessDeniedException("Nie znaleziono analizy AI lub brak dostępu."));
    }

    private void enforceUsageLimits(User user, AiConfig aiConfig) {
        ZonedDateTime nowPl = dateService.nowPolandZoned();
        OffsetDateTime startOfToday = nowPl.toLocalDate().atStartOfDay(nowPl.getZone()).toOffsetDateTime();
        OffsetDateTime startOfMonth = nowPl.toLocalDate().withDayOfMonth(1).atStartOfDay(nowPl.getZone()).toOffsetDateTime();

        Integer dailyLimit = user.getAiDailyAnalysisLimit();
        if (dailyLimit != null) {
            long dailyUsed = analysisRepository.countByOwnerUserIdAndCreatedAtGreaterThanEqual(user.getId(), startOfToday);
            if (dailyUsed >= dailyLimit) {
                throw new AiUsageLimitExceededException(
                        "Osiągnięto dzienny limit analiz AI dla Twojego konta (" + dailyUsed + " / " + dailyLimit + ")."
                );
            }
        }

        Long userMonthlyTokenLimit = user.getAiMonthlyTokenLimit();
        if (userMonthlyTokenLimit != null) {
            long userMonthlyUsed = analysisRepository.sumMonthlyTokensByOwner(user.getId(), startOfMonth);
            if (userMonthlyUsed >= userMonthlyTokenLimit) {
                throw new AiUsageLimitExceededException(
                        "Osiągnięto miesięczny limit tokenów AI dla Twojego konta (" + userMonthlyUsed + " / " + userMonthlyTokenLimit + ")."
                );
            }
        }

        Long configMonthlyLimit = aiConfig.getMonthlyTokenLimit();
        if (configMonthlyLimit != null) {
            long configMonthlyUsed = analysisRepository.sumMonthlyTokensByConfig(aiConfig.getId(), startOfMonth);
            if (configMonthlyUsed >= configMonthlyLimit) {
                throw new AiUsageLimitExceededException(
                        "Osiągnięto miesięczny limit tokenów dla konfiguracji AI „" + aiConfig.getName()
                                + "” (" + configMonthlyUsed + " / " + configMonthlyLimit + ")."
                );
            }
        }
    }

    private User resolveUser(String username) {
        if (username != null && !username.isBlank()) {
            return currentUserService.requireByUsername(username);
        }
        return currentUserService.requireCurrentUser();
    }

    private Long resolveUserId(String username) {
        return resolveUser(username).getId();
    }

    private String formatRunLabel(FetchRun run) {
        return "#" + run.getDisplayNumber() + " (" + run.getSourceType() + ")";
    }

    private List<RawRecommendation> parseRawRecommendations(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            JsonNode arr = objectMapper.readTree(json);
            if (!arr.isArray()) return List.of();
            List<RawRecommendation> res = new ArrayList<>();
            for (JsonNode n : arr) {
                long tid = n.has("tenderId") ? n.path("tenderId").asLong(-1L) : n.path("tender_id").asLong(-1L);
                if (tid <= 0) continue;
                String conf = n.path("confidence").asString("MEDIUM");
                String reason = n.path("reason").asString("");
                res.add(new RawRecommendation(tid, conf, reason));
            }
            return res;
        } catch (Exception e) {
            return List.of();
        }
    }

    private List<AiAnalysisDetailDto.EndpointStatItem> parseEndpointStats(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            JsonNode arr = objectMapper.readTree(json);
            if (!arr.isArray()) return List.of();
            List<AiAnalysisDetailDto.EndpointStatItem> res = new ArrayList<>();
            for (JsonNode n : arr) {
                res.add(new AiAnalysisDetailDto.EndpointStatItem(
                        n.path("source").asString("Nieznane źródło"),
                        n.path("tenders_count").asInt(0),
                        n.path("missing_deadline_pct").asDouble(0.0),
                        n.path("missing_organization_pct").asDouble(0.0),
                        n.path("missing_description_pct").asDouble(0.0),
                        n.path("avg_description_length").asInt(0),
                        n.path("duplicate_titles_count").asInt(0),
                        n.path("avg_score").asDouble(0.0),
                        n.path("quality_score").asInt(0)
                ));
            }
            return res;
        } catch (Exception e) {
            return List.of();
        }
    }

    private List<AiAnalysisDetailDto.EndpointFindingItem> parseEndpointFindings(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            JsonNode arr = objectMapper.readTree(json);
            if (!arr.isArray()) return List.of();
            List<AiAnalysisDetailDto.EndpointFindingItem> res = new ArrayList<>();
            for (JsonNode n : arr) {
                res.add(new AiAnalysisDetailDto.EndpointFindingItem(
                        n.path("source").asString(""),
                        n.path("severity").asString("INFO"),
                        n.path("finding").asString("")
                ));
            }
            return res;
        } catch (Exception e) {
            return List.of();
        }
    }

    private AiAnalysisDetailDto.UsageInfo resolveUsage(AiAnalysis analysis) {
        if (analysis == null) return null;
        if (analysis.getInputTokens() != null
                || analysis.getOutputTokens() != null
                || analysis.getThinkingTokens() != null
                || analysis.getCachedTokens() != null
                || analysis.getTotalTokens() != null) {
            return new AiAnalysisDetailDto.UsageInfo(
                    analysis.getInputTokens(),
                    analysis.getOutputTokens(),
                    analysis.getThinkingTokens(),
                    analysis.getCachedTokens(),
                    analysis.getTotalTokens()
            );
        }
        return parseUsageJson(analysis.getUsageJson());
    }

    private AiAnalysisDetailDto.UsageInfo parseUsageJson(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            JsonNode n = objectMapper.readTree(json);
            if (n.isNull() || n.isMissingNode()) return null;
            Integer input = readNullableInt(n, "input_tokens", "prompt_tokens");
            Integer output = readNullableInt(n, "output_tokens", "completion_tokens");
            Integer thinking = readNullableInt(n, "thinking_tokens", "reasoning_tokens");
            Integer cached = readNullableInt(n, "cached_tokens", "cache_read_input_tokens");
            Integer total = readNullableInt(n, "total_tokens");
            if (input == null && output == null && thinking == null && cached == null && total == null) {
                return null;
            }
            return new AiAnalysisDetailDto.UsageInfo(input, output, thinking, cached, total);
        } catch (Exception e) {
            return null;
        }
    }

    private Integer readNullableInt(JsonNode node, String... fieldNames) {
        for (String name : fieldNames) {
            if (node.has(name) && !node.path(name).isNull() && !node.path(name).isMissingNode()) {
                return node.path(name).asInt();
            }
        }
        return null;
    }

    private int countJsonArray(String json) {
        if (json == null || json.isBlank()) return 0;
        try {
            JsonNode node = objectMapper.readTree(json);
            return node.isArray() ? node.size() : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    private List<Long> parseIdCsv(String csv) {
        if (csv == null || csv.isBlank()) return List.of();
        List<Long> res = new ArrayList<>();
        for (String part : csv.split(",")) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) continue;
            try {
                res.add(Long.parseLong(trimmed));
            } catch (NumberFormatException ignored) {
            }
        }
        return res;
    }

    private String extractSource(String desc) {
        return extractFieldFromDescription(desc, List.of("źródło:", "zrodlo:"));
    }

    private String extractSourceUrl(String desc) {
        if (desc == null || desc.isBlank()) return null;
        String labeled = extractFieldFromDescription(desc, List.of("link:", "url:", "adres:"));
        if (labeled != null && (labeled.startsWith("http://") || labeled.startsWith("https://"))) {
            return labeled;
        }
        Matcher m = HTTP_URL_PATTERN.matcher(desc);
        return m.find() ? m.group() : null;
    }

    private String extractFieldFromDescription(String desc, List<String> prefixes) {
        if (desc == null || desc.isBlank()) return null;
        for (String line : desc.split("\n")) {
            String trimmed = line.trim();
            String lower = trimmed.toLowerCase(Locale.ROOT);
            for (String prefix : prefixes) {
                if (lower.startsWith(prefix)) {
                    String val = trimmed.substring(trimmed.indexOf(':') + 1).trim();
                    if (!val.isEmpty()) return val;
                }
            }
        }
        return null;
    }

    private String extractBreakdownFromDesc(String desc) {
        if (desc == null || desc.isBlank()) return null;
        for (String line : desc.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("Punktacja kategorii:")) {
                return trimmed.substring("Punktacja kategorii:".length()).trim();
            }
        }
        return null;
    }

    private String stripBreakdownPrefix(String breakdown) {
        String trimmed = breakdown.trim();
        if (trimmed.startsWith("Punktacja kategorii:")) {
            return trimmed.substring("Punktacja kategorii:".length()).trim();
        }
        return trimmed;
    }

    private record RawRecommendation(Long tenderId, String confidence, String reason) {}
}
