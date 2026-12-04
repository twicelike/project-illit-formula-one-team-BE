package project.illit.smedia.audit.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import project.illit.smedia.audit.dto.AuditLogResponse;
import project.illit.smedia.audit.dto.AuditLogSummaryResponse;
import project.illit.smedia.audit.service.AuditLogService;
import project.illit.smedia.common.dto.ApiResponse;
import project.illit.smedia.common.dto.PageResponse;
import project.illit.smedia.common.ratelimit.RateLimit;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/v1/admin/audit-logs")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AuditLogController {

    private final AuditLogService auditLogService;

    @RateLimit(limit = 60, windowSeconds = 60, name = "admin-audit-logs-list")
    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<AuditLogResponse>>> listAuditLogs(
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String tableName,
            @RequestParam(required = false) Integer adminId,
            @RequestParam(required = false) Integer recordId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        var pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100));
        return ResponseEntity.ok(ApiResponse.ok(
                auditLogService.searchAuditLogs(action, tableName, adminId, recordId, keyword, from, to, pageable)
        ));
    }

    @RateLimit(limit = 30, windowSeconds = 60, name = "admin-audit-logs-summary")
    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<AuditLogSummaryResponse>> getSummary() {
        return ResponseEntity.ok(ApiResponse.ok(auditLogService.getSummary()));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "admin-audit-logs-detail")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<AuditLogResponse>> getAuditLogDetail(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(auditLogService.getAuditLogDetail(id)));
    }
}
