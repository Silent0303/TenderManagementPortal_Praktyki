package com.przetargi.java_backend.service;

import com.przetargi.java_backend.entity.FetchRun;
import com.przetargi.java_backend.entity.SmtpAccount;
import com.przetargi.java_backend.entity.User;
import com.przetargi.java_backend.entity.enums.ResourceAction;
import com.przetargi.java_backend.entity.enums.ResourceType;
import com.przetargi.java_backend.repository.FetchRunRepository;
import com.przetargi.java_backend.repository.SmtpAccountRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class ReportEmailService {

    private final SmtpAccountRepository smtpAccountRepository;
    private final FetchRunRepository fetchRunRepository;
    private final ReportExportService reportExportService;
    private final CurrentUserService currentUserService;
    private final PermissionService permissionService;
    private final HttpClient httpClient;

    @Value("${app.worker.url:${SCRAPER_SERVICE_URL:http://ingestion-worker:8000}}")
    private String workerBaseUrl;

    @Value("${app.internal-api-key}")
    private String internalApiKey;

    @Autowired
    public ReportEmailService(
            SmtpAccountRepository smtpAccountRepository,
            FetchRunRepository fetchRunRepository,
            ReportExportService reportExportService,
            CurrentUserService currentUserService,
            PermissionService permissionService
    ) {
        this.smtpAccountRepository = smtpAccountRepository;
        this.fetchRunRepository = fetchRunRepository;
        this.reportExportService = reportExportService;
        this.currentUserService = currentUserService;
        this.permissionService = permissionService;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();
    }

    public ReportEmailService(
            SmtpAccountRepository smtpAccountRepository,
            FetchRunRepository fetchRunRepository,
            ReportExportService reportExportService
    ) {
        this(smtpAccountRepository, fetchRunRepository, reportExportService, null, null);
    }

    public TenderExecutionService.EmailDispatchResult sendRunsToEmails(
            List<Long> runIds,
            List<String> emails,
            String subject,
            Long smtpAccountId
    ) throws Exception {
        if (smtpAccountId == null) {
            throw new IllegalArgumentException("Nie wybrano konta SMTP.");
        }
        if (currentUserService != null && permissionService != null && currentUserService.getCurrentUsername().isPresent()) {
            User currentUser = currentUserService.requireCurrentUser();
            permissionService.requireAction(currentUser, ResourceType.SMTP_ACCOUNT, ResourceAction.USE);
            permissionService.requireResourceAccess(currentUser, ResourceType.SMTP_ACCOUNT, smtpAccountId);
        }
        SmtpAccount smtpAccount = smtpAccountRepository.findById(smtpAccountId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono wybranego konta SMTP."));

        List<FetchRun> runs = fetchRunRepository.findAllById(runIds);
        String payloadJson = reportExportService.buildWorkerExcelPayload(runs, emails, subject, smtpAccount);

        String baseUrl = workerBaseUrl.replaceAll("/+$", "");
        HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/excel/email"))
                .timeout(Duration.ofSeconds(25))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payloadJson));
        if (internalApiKey != null && !internalApiKey.isBlank()) {
            reqBuilder.header("X-API-KEY", internalApiKey);
        }

        HttpResponse<String> resp = httpClient.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            String errMsg = resp.body();
            try {
                Map<String, Object> errMap = JsonParserFactory.getJsonParser().parseMap(resp.body());
                if (errMap.get("detail") != null) {
                    errMsg = String.valueOf(errMap.get("detail"));
                }
            } catch (Exception ignored) {
            }
            throw new IllegalArgumentException(errMsg != null && !errMsg.isBlank()
                    ? errMsg
                    : "Błąd wysyłki e-mail (HTTP " + resp.statusCode() + ").");
        }
        Map<String, Object> map = JsonParserFactory.getJsonParser().parseMap(resp.body());

        return new TenderExecutionService.EmailDispatchResult(
                Boolean.TRUE.equals(map.get("sent")),
                String.valueOf(map.get("message")),
                map.get("filename") != null ? String.valueOf(map.get("filename")) : "raport_przetargi.xlsx"
        );
    }

    public List<String> parseEmails(String raw) {
        List<String> res = new ArrayList<>();
        if (raw == null || raw.isBlank()) return res;
        for (String part : raw.split("[,;]")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty() && trimmed.contains("@")) res.add(trimmed);
        }
        return res;
    }
}
