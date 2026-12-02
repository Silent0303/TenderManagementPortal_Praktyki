package com.przetargi.java_backend.service;

import com.przetargi.java_backend.entity.ApiEndpoint;
import com.przetargi.java_backend.entity.Tender;
import com.przetargi.java_backend.entity.TenderUpdate;
import com.przetargi.java_backend.entity.UserTender;
import com.przetargi.java_backend.entity.enums.TenderStatus;
import com.przetargi.java_backend.repository.ApiEndpointRepository;
import com.przetargi.java_backend.repository.TenderRepository;
import com.przetargi.java_backend.repository.TenderUpdateRepository;
import com.przetargi.java_backend.repository.UserTenderRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class ObservedTenderUpdateService {

    private static final long EXPIRED_BUFFER_HOURS = 24L;
    private static final long MAX_FALLBACK_WINDOW_DAYS = 30L;
    private static final long DIRECT_REQUEST_DELAY_MS = 350L;
    private static final Pattern PAGE_NUMBER_PATTERN = Pattern.compile("(?i)[?&]PageNumber=\\d+");

    private final TenderRepository tenderRepository;
    private final UserTenderRepository userTenderRepository;
    private final TenderUpdateRepository tenderUpdateRepository;
    private final ApiEndpointRepository endpointRepository;
    private final TenderSourceFetchService sourceFetchService;
    private final TenderDateService dateService;

    public ObservedTenderUpdateService(
            TenderRepository tenderRepository,
            UserTenderRepository userTenderRepository,
            TenderUpdateRepository tenderUpdateRepository,
            ApiEndpointRepository endpointRepository,
            TenderSourceFetchService sourceFetchService,
            TenderDateService dateService
    ) {
        this.tenderRepository = tenderRepository;
        this.userTenderRepository = userTenderRepository;
        this.tenderUpdateRepository = tenderUpdateRepository;
        this.endpointRepository = endpointRepository;
        this.sourceFetchService = sourceFetchService;
        this.dateService = dateService;
    }

    /**
     * Sprawdza aktualizacje dla wszystkich unikalnych przetargów obserwowanych (INTERESTED)
     * przez przynajmniej jednego użytkownika w user_tenders (domyślnie pomija wygasłe >24h temu).
     */
    public TenderExecutionService.ObservedCheckSummary checkUpdatesForObservedTenders() {
        return checkUpdatesForObservedTenders(false);
    }

    public TenderExecutionService.ObservedCheckSummary checkUpdatesForObservedTenders(boolean includeExpired) {
        List<Tender> observedTenders = userTenderRepository.findDistinctTendersByStatus(TenderStatus.INTERESTED);
        return checkUpdatesForTenderList(observedTenders, includeExpired, false);
    }

    /**
     * Sprawdza aktualizacje wyłącznie dla przetargów obserwowanych przez wskazanego użytkownika.
     */
    public TenderExecutionService.ObservedCheckSummary checkUpdatesForUser(Long userId) {
        return checkUpdatesForUser(userId, false);
    }

    public TenderExecutionService.ObservedCheckSummary checkUpdatesForUser(Long userId, boolean includeExpired) {
        if (userId == null) {
            return new TenderExecutionService.ObservedCheckSummary(0, 0, 0, 0, List.of());
        }
        Map<Long, Tender> distinct = new LinkedHashMap<>();
        for (UserTender ut : userTenderRepository.findByUserIdAndStatusOrderByIdAsc(userId, TenderStatus.INTERESTED)) {
            if (ut.getTender() != null && ut.getTender().getId() != null) {
                distinct.putIfAbsent(ut.getTender().getId(), ut.getTender());
            }
        }
        return checkUpdatesForTenderList(new ArrayList<>(distinct.values()), includeExpired, false);
    }

    /**
     * Ręczne sprawdzenie pojedynczego przetargu — zawsze sprawdza nawet jeśli termin już minął.
     */
    public TenderExecutionService.ObservedCheckSummary checkUpdatesForSingleTender(Long tenderId) {
        if (tenderId == null) {
            return new TenderExecutionService.ObservedCheckSummary(0, 0, 0, 0, List.of());
        }
        Optional<Tender> tenderOpt = tenderRepository.findById(tenderId);
        if (tenderOpt.isEmpty()) {
            return new TenderExecutionService.ObservedCheckSummary(0, 0, 0, 0, List.of());
        }
        return checkUpdatesForTenderList(List.of(tenderOpt.get()), true, true);
    }

    private TenderExecutionService.ObservedCheckSummary checkUpdatesForTenderList(
            List<Tender> observedTenders,
            boolean includeExpired,
            boolean singleTenderMode
    ) {
        if (observedTenders == null || observedTenders.isEmpty()) {
            return new TenderExecutionService.ObservedCheckSummary(0, 0, 0, 0, List.of());
        }

        // Deduplikacja per tender_id
        Map<Long, Tender> distinctById = new LinkedHashMap<>();
        for (Tender t : observedTenders) {
            if (t != null && t.getId() != null) {
                distinctById.putIfAbsent(t.getId(), t);
            }
        }

        OffsetDateTime nowPl = dateService.nowPoland();
        List<Tender> eligibleTenders = new ArrayList<>();
        int skippedExpiredCount = 0;

        for (Tender t : distinctById.values()) {
            OffsetDateTime effectiveDeadline = resolveEffectiveDeadline(t);
            if (!includeExpired && dateService.isExpiredBeyondBuffer(effectiveDeadline, nowPl, EXPIRED_BUFFER_HOURS)) {
                skippedExpiredCount++;
                continue;
            }
            eligibleTenders.add(t);
        }

        if (eligibleTenders.isEmpty()) {
            return new TenderExecutionService.ObservedCheckSummary(0, 0, 0, skippedExpiredCount, List.of());
        }

        List<ApiEndpoint> activeEndpoints = endpointRepository.findByIsActiveTrue();
        if (activeEndpoints.isEmpty()) {
            return new TenderExecutionService.ObservedCheckSummary(
                    0,
                    0,
                    0,
                    skippedExpiredCount,
                    List.of(new TenderExecutionService.SourceLog(
                            "Źródła API", false, 0, "Brak aktywnych endpointów do sprawdzenia."))
            );
        }

        Map<String, ApiEndpoint> activeEndpointByNameLower = new LinkedHashMap<>();
        for (ApiEndpoint ep : activeEndpoints) {
            if (ep.getName() != null && !ep.getName().isBlank()) {
                activeEndpointByNameLower.putIfAbsent(ep.getName().trim().toLowerCase(), ep);
            }
        }

        Map<Long, List<Tender>> tendersByEndpointId = new LinkedHashMap<>();
        List<Tender> unmappedTenders = new ArrayList<>();
        List<TenderExecutionService.SourceLog> logs = new ArrayList<>();

        for (Tender t : eligibleTenders) {
            String srcName = extractSourceName(t);
            ApiEndpoint matchedEp = srcName != null
                    ? activeEndpointByNameLower.get(srcName.trim().toLowerCase())
                    : null;
            if (matchedEp != null) {
                tendersByEndpointId.computeIfAbsent(matchedEp.getId(), k -> new ArrayList<>()).add(t);
            } else if (singleTenderMode && srcName != null && isInactiveEndpointName(srcName)) {
                logs.add(new TenderExecutionService.SourceLog(
                        srcName,
                        false,
                        0,
                        "Źródło \"" + srcName + "\" jest obecnie wyłączone — włącz je w zakładce Endpointy, aby sprawdzić aktualizacje."
                ));
            } else {
                unmappedTenders.add(t);
            }
        }

        int checkedEndpoints = 0;
        int totalUpdatesFound = 0;
        Set<Long> checkedTenderIds = new HashSet<>();

        for (ApiEndpoint ep : activeEndpoints) {
            List<Tender> mappedForEp = tendersByEndpointId.getOrDefault(ep.getId(), List.of());

            List<DirectTarget> directTargets = new ArrayList<>();
            List<Tender> fallbackTenders = new ArrayList<>();

            boolean hasDetailTemplate = ep.getDetailUrlTemplate() != null && !ep.getDetailUrlTemplate().isBlank();
            for (Tender t : mappedForEp) {
                if (hasDetailTemplate) {
                    String detailUrl = sourceFetchService.buildDetailUrl(ep.getDetailUrlTemplate(), t);
                    if (detailUrl != null) {
                        directTargets.add(new DirectTarget(t, detailUrl));
                        continue;
                    }
                }
                fallbackTenders.add(t);
            }
            fallbackTenders.addAll(unmappedTenders);

            if (directTargets.isEmpty() && fallbackTenders.isEmpty()) {
                continue;
            }

            checkedEndpoints++;
            int epUpdates = 0;
            int directSuccessCount = 0;
            int directErrorCount = 0;
            String lastDirectError = null;
            boolean rateLimited = false;
            boolean fallbackRan = false;
            boolean fallbackOk = true;
            String fallbackError = null;
            int fallbackFetchedCount = 0;
            LocalDate fallbackWindowStart = null;

            // --- ETAP 1: Tryb bezpośredni (po ID / detailUrlTemplate) ---
            for (int i = 0; i < directTargets.size(); i++) {
                if (rateLimited) {
                    break;
                }
                if (i > 0) {
                    sleepQuietly(DIRECT_REQUEST_DELAY_MS);
                }
                DirectTarget target = directTargets.get(i);
                Tender observed = target.tender();
                try {
                    List<TenderSourceFetchService.RawItem> rawItems =
                            sourceFetchService.fetchItemsFromDetailUrl(ep, target.detailUrl());

                    List<TenderSourceFetchService.RawItem> ordered = orderRawItemsChronologically(rawItems);
                    for (TenderSourceFetchService.RawItem item : ordered) {
                        String title = (item.title() != null && !item.title().isBlank())
                                ? item.title().trim() : "Ogloszenie przetargowe";
                        String description = item.description() != null ? item.description().trim() : "";
                        String externalId = sourceFetchService.normalizeExternalId(item.externalId(), title, ep.getId());
                        String groupKey = sourceFetchService.normalizeGroupKey(item.groupKey(), title);
                        OffsetDateTime deadline = item.submissionDeadline() != null
                                ? item.submissionDeadline() : dateService.extractDeadlineFromText(description);

                        if (recordObservedUpdateIfChanged(
                                observed, externalId, title, description, deadline, groupKey, nowPl)) {
                            epUpdates++;
                            totalUpdatesFound++;
                        }
                    }

                    markTenderChecked(observed, nowPl);
                    checkedTenderIds.add(observed.getId());
                    directSuccessCount++;
                } catch (TenderSourceFetchService.HttpRateLimitException rateEx) {
                    rateLimited = true;
                    directErrorCount++;
                    lastDirectError = rateEx.getMessage();
                } catch (Exception ex) {
                    directErrorCount++;
                    lastDirectError = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
                }
            }

            // --- ETAP 2: Tryb fallback (dynamiczne okno czasowe od najstarszego aktywnego obserwowanego, max 30 dni) ---
            if (!fallbackTenders.isEmpty() && !rateLimited) {
                fallbackRan = true;
                try {
                    fallbackWindowStart = computeFallbackWindowStart(fallbackTenders, nowPl);
                    List<TenderSourceFetchService.RawItem> rawItems = shouldUseExpandedWindow(ep)
                            ? sourceFetchService.fetchItemsForObservedWindow(ep, fallbackWindowStart)
                            : sourceFetchService.fetchItems(ep);
                    fallbackFetchedCount = rawItems.size();

                    Set<Long> matchedInFallback = new HashSet<>();
                    for (TenderSourceFetchService.RawItem item : rawItems) {
                        String title = (item.title() != null && !item.title().isBlank())
                                ? item.title().trim() : "Ogloszenie przetargowe";
                        String description = item.description() != null ? item.description().trim() : "";
                        String externalId = sourceFetchService.normalizeExternalId(item.externalId(), title, ep.getId());
                        String groupKey = sourceFetchService.normalizeGroupKey(item.groupKey(), title);
                        OffsetDateTime deadline = item.submissionDeadline() != null
                                ? item.submissionDeadline() : dateService.extractDeadlineFromText(description);

                        Optional<Tender> matchedOpt = findMatchingObservedTender(fallbackTenders, externalId, groupKey, title);
                        if (matchedOpt.isEmpty()) continue;

                        Tender matched = matchedOpt.get();
                        matchedInFallback.add(matched.getId());
                        if (recordObservedUpdateIfChanged(
                                matched, externalId, title, description, deadline, groupKey, nowPl)) {
                            epUpdates++;
                            totalUpdatesFound++;
                        }
                    }

                    // Oznacz sprawdzone przetargi należące do tego endpointu (oraz dopasowane unmapped)
                    Set<Long> mappedIdsForEp = new HashSet<>();
                    for (Tender t : mappedForEp) {
                        mappedIdsForEp.add(t.getId());
                    }
                    for (Tender t : fallbackTenders) {
                        if (mappedIdsForEp.contains(t.getId()) || matchedInFallback.contains(t.getId())) {
                            markTenderChecked(t, nowPl);
                            checkedTenderIds.add(t.getId());
                        }
                    }
                } catch (Exception e) {
                    fallbackOk = false;
                    fallbackError = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                }
            }

            boolean epSucceeded = (directSuccessCount > 0 || (fallbackRan && fallbackOk)) && !rateLimited;
            if (epSucceeded) {
                ep.setLastSyncAt(nowPl);
                endpointRepository.save(ep);
            }

            String logMsg = buildEndpointLogMessage(
                    directTargets.size(),
                    directSuccessCount,
                    directErrorCount,
                    lastDirectError,
                    rateLimited,
                    fallbackRan,
                    fallbackOk,
                    fallbackError,
                    fallbackFetchedCount,
                    fallbackWindowStart,
                    epUpdates
            );
            logs.add(new TenderExecutionService.SourceLog(ep.getName(), epSucceeded, epUpdates, logMsg));
        }

        return new TenderExecutionService.ObservedCheckSummary(
                checkedEndpoints,
                checkedTenderIds.size(),
                totalUpdatesFound,
                skippedExpiredCount,
                logs
        );
    }

    private String buildEndpointLogMessage(
            int directTotal,
            int directOk,
            int directErr,
            String lastDirectErr,
            boolean rateLimited,
            boolean fallbackRan,
            boolean fallbackOk,
            String fallbackErr,
            int fallbackFetched,
            LocalDate fallbackWindowStart,
            int epUpdates
    ) {
        List<String> parts = new ArrayList<>();
        if (directTotal > 0) {
            StringBuilder sb = new StringBuilder();
            sb.append("Tryb bezpośredni (po ID): sprawdzono ").append(directOk).append("/").append(directTotal);
            if (directErr > 0) {
                sb.append(" (błędy: ").append(directErr);
                if (lastDirectErr != null && !lastDirectErr.isBlank()) {
                    sb.append(" — ").append(lastDirectErr);
                }
                sb.append(")");
            }
            if (rateLimited) {
                sb.append(" [przerwano dalsze odpytywanie tego źródła po HTTP 429]");
            }
            parts.add(sb.toString());
        }
        if (fallbackRan) {
            if (fallbackOk) {
                String windowInfo = fallbackWindowStart != null ? "okno od " + fallbackWindowStart + ", " : "";
                parts.add("Tryb fallback (" + windowInfo + fallbackFetched + " ogłoszeń)");
            } else {
                parts.add("Błąd fallback: " + fallbackErr);
            }
        }
        if (epUpdates > 0) {
            parts.add("Wykryto " + epUpdates + " aktualizacji");
        } else if (parts.isEmpty() || (directErr == 0 && fallbackOk && !rateLimited)) {
            parts.add("Brak nowych zmian");
        }
        return String.join(" • ", parts) + ".";
    }

    private OffsetDateTime resolveEffectiveDeadline(Tender t) {
        if (t == null) return null;
        if (t.getId() != null) {
            List<TenderUpdate> updates = tenderUpdateRepository.findByTenderIdOrderByVersionNumberDesc(t.getId());
            if (updates != null) {
                for (TenderUpdate u : updates) {
                    if (u.getSubmissionDeadline() != null) {
                        return u.getSubmissionDeadline();
                    }
                }
            }
        }
        if (t.getSubmissionDeadline() != null) {
            return t.getSubmissionDeadline();
        }
        return dateService.extractDeadlineFromDescription(t.getDescription());
    }

    private LocalDate computeFallbackWindowStart(List<Tender> tenders, OffsetDateTime nowPl) {
        LocalDate today = nowPl.atZoneSameInstant(TenderDateService.POLAND_ZONE).toLocalDate();
        LocalDate minAllowed = today.minusDays(MAX_FALLBACK_WINDOW_DAYS);
        LocalDate oldest = today;

        for (Tender t : tenders) {
            OffsetDateTime ref = t.getPublicationDate() != null ? t.getPublicationDate() : t.getCreatedAt();
            if (ref != null) {
                LocalDate refDate = ref.atZoneSameInstant(TenderDateService.POLAND_ZONE).toLocalDate();
                if (refDate.isBefore(oldest)) {
                    oldest = refDate;
                }
            }
        }
        LocalDate withBuffer = oldest.minusDays(1);
        return withBuffer.isBefore(minAllowed) ? minAllowed : withBuffer;
    }

    private boolean shouldUseExpandedWindow(ApiEndpoint ep) {
        if (ep == null) return false;
        String url = ep.getUrl();
        String payload = ep.getPayload();
        if (url != null && (url.contains("{") || PAGE_NUMBER_PATTERN.matcher(url).find())) {
            return true;
        }
        return payload != null && payload.contains("{");
    }

    private List<TenderSourceFetchService.RawItem> orderRawItemsChronologically(
            List<TenderSourceFetchService.RawItem> rawItems
    ) {
        if (rawItems == null || rawItems.size() <= 1) {
            return rawItems != null ? rawItems : List.of();
        }
        boolean anyPubDate = rawItems.stream().anyMatch(i -> i.publicationDate() != null);
        if (!anyPubDate) {
            return rawItems;
        }
        List<TenderSourceFetchService.RawItem> copy = new ArrayList<>(rawItems);
        copy.sort(Comparator.comparing(
                TenderSourceFetchService.RawItem::publicationDate,
                Comparator.nullsLast(Comparator.naturalOrder())
        ));
        return copy;
    }

    private void markTenderChecked(Tender tender, OffsetDateTime checkedAt) {
        if (tender == null || tender.getId() == null) return;
        tender.setLastUpdateCheckedAt(checkedAt);
        tenderRepository.save(tender);
    }

    private String extractSourceName(Tender tender) {
        if (tender == null || tender.getDescription() == null || tender.getDescription().isBlank()) {
            return null;
        }
        for (String line : tender.getDescription().split("\n")) {
            String trimmed = line.trim();
            if (trimmed.toLowerCase().startsWith("źródło:") || trimmed.toLowerCase().startsWith("zrodlo:")) {
                int idx = trimmed.indexOf(':');
                String val = idx >= 0 ? trimmed.substring(idx + 1).trim() : "";
                if (!val.isEmpty()) {
                    return val;
                }
            }
        }
        return null;
    }

    private boolean isInactiveEndpointName(String sourceName) {
        if (sourceName == null || sourceName.isBlank()) return false;
        String target = sourceName.trim().toLowerCase();
        for (ApiEndpoint ep : endpointRepository.findAll()) {
            if (ep.getName() != null
                    && ep.getName().trim().toLowerCase().equals(target)
                    && !Boolean.TRUE.equals(ep.getIsActive())) {
                return true;
            }
        }
        return false;
    }

    private void sleepQuietly(long millis) {
        if (millis <= 0) return;
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public Optional<Tender> findMatchingObservedTender(
            List<Tender> observedTenders,
            String externalId,
            String groupKey,
            String title
    ) {
        if (observedTenders == null || observedTenders.isEmpty()) return Optional.empty();
        for (Tender t : observedTenders) {
            if (externalId != null && externalId.equalsIgnoreCase(t.getExternalId())) return Optional.of(t);
        }
        if (groupKey != null && !groupKey.isBlank()) {
            for (Tender t : observedTenders) {
                if (groupKey.equals(t.getGroupKey())) return Optional.of(t);
            }
        }
        String normTitle = sourceFetchService.normalizeTitleForGrouping(title);
        if (normTitle.length() >= 18) {
            for (Tender t : observedTenders) {
                if (normTitle.equals(sourceFetchService.normalizeTitleForGrouping(t.getTitle()))) return Optional.of(t);
            }
        }
        return Optional.empty();
    }

    public boolean recordObservedUpdateIfChanged(
            Tender observed,
            String incomingExtId,
            String incomingTitle,
            String incomingDescription,
            OffsetDateTime incomingDeadline,
            String incomingGroupKey,
            OffsetDateTime nowPl
    ) {
        if (observed == null || observed.getId() == null) return false;

        boolean metaTouched = false;
        if ((observed.getGroupKey() == null || observed.getGroupKey().isBlank()) && incomingGroupKey != null) {
            observed.setGroupKey(incomingGroupKey);
            metaTouched = true;
        }

        List<TenderUpdate> existingUpdates = tenderUpdateRepository.findByTenderIdOrderByVersionNumberDesc(observed.getId());
        TenderUpdate latest = existingUpdates.isEmpty() ? null : existingUpdates.get(0);

        String incomingNormDesc = normalizeDescriptionForDiff(incomingDescription);
        String incomingNormTitle = normalizeForDiff(incomingTitle);

        // 1. Sprawdź czy przychodząca wersja nie jest duplikatem pierwotnego (bazowego) ogłoszenia
        boolean matchesOriginal = equalsIgnoreCaseNullable(observed.getExternalId(), incomingExtId)
                && normalizeForDiff(observed.getTitle()).equals(incomingNormTitle)
                && (incomingDeadline == null || dateService.sameInstant(observed.getSubmissionDeadline(), incomingDeadline))
                && normalizeDescriptionForDiff(observed.getDescription()).equals(incomingNormDesc);
        if (matchesOriginal) {
            if (metaTouched) tenderRepository.save(observed);
            return false;
        }

        // 2. Sprawdź czy przychodząca wersja nie istnieje już w historii tender_updates
        for (TenderUpdate prev : existingUpdates) {
            if (equalsIgnoreCaseNullable(prev.getExternalId(), incomingExtId)
                    && normalizeForDiff(prev.getTitle()).equals(incomingNormTitle)
                    && (incomingDeadline == null || dateService.sameInstant(prev.getSubmissionDeadline(), incomingDeadline))
                    && normalizeDescriptionForDiff(prev.getDescription()).equals(incomingNormDesc)) {
                if (metaTouched) tenderRepository.save(observed);
                return false;
            }
        }

        String baseExtId = latest != null ? latest.getExternalId() : observed.getExternalId();
        String baseTitle = latest != null ? latest.getTitle() : observed.getTitle();
        String baseDesc = latest != null ? latest.getDescription() : observed.getDescription();
        OffsetDateTime baseDeadline = latest != null ? latest.getSubmissionDeadline() : observed.getSubmissionDeadline();

        boolean extIdChanged = incomingExtId != null && !incomingExtId.equalsIgnoreCase(baseExtId);
        boolean titleChanged = !incomingNormTitle.equals(normalizeForDiff(baseTitle));
        boolean deadlineChanged = incomingDeadline != null && !dateService.sameInstant(baseDeadline, incomingDeadline);
        boolean descChanged = !incomingNormDesc.equals(normalizeDescriptionForDiff(baseDesc));

        if (!extIdChanged && !titleChanged && !deadlineChanged && !descChanged) {
            if (metaTouched) tenderRepository.save(observed);
            return false;
        }

        List<String> changes = new ArrayList<>();
        if (deadlineChanged && incomingDeadline != null) {
            String oldStr = baseDeadline != null ? dateService.formatPolandDateTime(baseDeadline) : "brak";
            String newStr = dateService.formatPolandDateTime(incomingDeadline);
            changes.add("Zmiana terminu składania ofert: " + oldStr + " → " + newStr);
        }
        if (extIdChanged) changes.add("Nowe powiązane ogłoszenie (ID: " + incomingExtId + ")");
        if (titleChanged) changes.add("Zmiana tytułu postępowania");
        if (descChanged) changes.add("Zaktualizowano treść / parametry ogłoszenia");

        String changeSummary = String.join(" • ", changes);

        TenderUpdate update = new TenderUpdate();
        update.setTenderId(observed.getId());
        update.setVersionNumber(latest != null ? (latest.getVersionNumber() + 1) : 1);
        update.setExternalId(sourceFetchService.truncateString(incomingExtId, 150));
        update.setTitle(incomingTitle);
        update.setDescription(incomingDescription);
        update.setSubmissionDeadline(incomingDeadline != null ? incomingDeadline : baseDeadline);
        update.setChangeSummary(changeSummary);
        update.setIsRead(false);
        update.setDetectedAt(nowPl);
        tenderUpdateRepository.save(update);

        observed.setHasUnreadUpdate(true);
        observed.setLastUpdatedAt(nowPl);
        if (observed.getSubmissionDeadline() == null && incomingDeadline != null) {
            observed.setSubmissionDeadline(incomingDeadline);
        }
        tenderRepository.save(observed);

        List<UserTender> observers = userTenderRepository.findByTenderIdAndStatus(observed.getId(), TenderStatus.INTERESTED);
        if (!observers.isEmpty()) {
            for (UserTender ut : observers) {
                ut.setHasUnreadUpdate(true);
                ut.setUpdatedAt(nowPl);
            }
            userTenderRepository.saveAll(observers);
        }
        return true;
    }

    private boolean equalsIgnoreCaseNullable(String a, String b) {
        if (a == null && b == null) return true;
        if (a == null || b == null) return false;
        return a.equalsIgnoreCase(b);
    }

    private String normalizeForDiff(String text) {
        return text == null ? "" : text.replaceAll("\\s+", " ").trim().toLowerCase();
    }

    private String normalizeDescriptionForDiff(String desc) {
        if (desc == null || desc.isBlank()) return "";
        StringBuilder sb = new StringBuilder();
        for (String line : desc.split("\n")) {
            String t = line.trim();
            if (t.isEmpty() || t.toLowerCase().startsWith("punktacja kategorii:")) continue;
            sb.append(t).append(" ");
        }
        return sb.toString().replaceAll("\\s+", " ").trim().toLowerCase();
    }

    private record DirectTarget(Tender tender, String detailUrl) {}
}
