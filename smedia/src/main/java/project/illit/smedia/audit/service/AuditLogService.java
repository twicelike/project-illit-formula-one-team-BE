package project.illit.smedia.audit.service;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import project.illit.smedia.audit.dto.AuditLogResponse;
import project.illit.smedia.audit.dto.AuditLogSummaryResponse;
import project.illit.smedia.audit.entity.AuditAction;
import project.illit.smedia.audit.entity.AuditLog;
import project.illit.smedia.audit.repository.AuditLogRepository;
import project.illit.smedia.common.dto.PageResponse;
import project.illit.smedia.common.exception.ResourceNotFoundException;
import project.illit.smedia.common.security.CustomUserDetails;
import project.illit.smedia.user.entity.User;
import project.illit.smedia.user.repository.UserRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AuditLogService {

    private static final List<String> SENSITIVE_KEY_TOKENS = List.of(
            "password",
            "passwordhash",
            "secret",
            "token",
            "authorization",
            "servicerolekey",
            "apikey"
    );

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;

    @Transactional
    public void record(
            AuditAction action,
            String tableName,
            Integer recordId,
            Map<String, Object> oldValues,
            Map<String, Object> newValues
    ) {
        recordForAdmin(null, action, tableName, recordId, oldValues, newValues);
    }

    @Transactional
    public void recordForAdmin(
            Integer explicitAdminId,
            AuditAction action,
            String tableName,
            Integer recordId,
            Map<String, Object> oldValues,
            Map<String, Object> newValues
    ) {
        if (action == null || tableName == null || tableName.isBlank()) {
            return;
        }
        Integer resolvedAdminId = explicitAdminId != null ? explicitAdminId : resolveCurrentUserId();
        User admin = resolvedAdminId != null ? userRepository.findById(resolvedAdminId).orElse(null) : null;

        AuditLog entry = AuditLog.builder()
                .admin(admin)
                .action(action.name())
                .tableName(tableName.trim())
                .recordId(recordId)
                .oldValues(sanitizeMap(oldValues))
                .newValues(sanitizeMap(newValues))
                .build();

        auditLogRepository.save(entry);
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> searchAuditLogs(
            String action,
            String tableName,
            Integer adminId,
            Integer recordId,
            String keyword,
            LocalDateTime from,
            LocalDateTime to,
            Pageable pageable
    ) {
        Specification<AuditLog> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (action != null && !action.isBlank()) {
                predicates.add(cb.equal(cb.upper(root.get("action")), action.trim().toUpperCase(Locale.ROOT)));
            }
            if (tableName != null && !tableName.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("tableName")), tableName.trim().toLowerCase(Locale.ROOT)));
            }
            if (adminId != null) {
                predicates.add(cb.equal(root.get("admin").get("id"), adminId));
            }
            if (recordId != null) {
                predicates.add(cb.equal(root.get("recordId"), recordId));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), to));
            }
            if (keyword != null && !keyword.isBlank()) {
                String pattern = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
                Join<AuditLog, User> adminJoin = root.join("admin", JoinType.LEFT);
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("action")), pattern),
                        cb.like(cb.lower(root.get("tableName")), pattern),
                        cb.like(cb.lower(adminJoin.get("name")), pattern),
                        cb.like(cb.lower(adminJoin.get("email")), pattern)
                ));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Pageable sortedPageable = PageRequest.of(
                Math.max(0, pageable.getPageNumber()),
                Math.min(Math.max(1, pageable.getPageSize()), 100),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"))
        );

        Page<AuditLogResponse> mapped = auditLogRepository.findAll(spec, sortedPageable)
                .map(this::toResponse);
        return PageResponse.from(mapped);
    }

    @Transactional(readOnly = true)
    public AuditLogResponse getAuditLogDetail(Long id) {
        AuditLog entry = auditLogRepository.findWithAdminById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Audit log not found: " + id));
        return toResponse(entry);
    }

    @Transactional(readOnly = true)
    public AuditLogSummaryResponse getSummary() {
        long totalLogs = auditLogRepository.count();
        long last24hCount = auditLogRepository.countByCreatedAtAfter(LocalDateTime.now().minusHours(24));
        List<String> availableTables = auditLogRepository.findDistinctTableNames();
        List<String> availableActions = auditLogRepository.findDistinctActions();
        Map<String, Long> countsByTable = new LinkedHashMap<>();
        for (Object[] row : auditLogRepository.countGroupedByTableName()) {
            if (row != null && row.length >= 2 && row[0] != null && row[1] instanceof Number count) {
                countsByTable.put(row[0].toString(), count.longValue());
            }
        }
        return AuditLogSummaryResponse.builder()
                .totalLogs(totalLogs)
                .last24hCount(last24hCount)
                .distinctTableCount(availableTables.size())
                .availableTables(availableTables)
                .availableActions(availableActions)
                .countsByTable(countsByTable)
                .build();
    }

    private Integer resolveCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof CustomUserDetails userDetails) {
            return userDetails.getId();
        }
        return null;
    }

    private AuditLogResponse toResponse(AuditLog entry) {
        User admin = entry.getAdmin();
        return AuditLogResponse.builder()
                .id(entry.getId())
                .adminId(admin != null ? admin.getId() : null)
                .adminName(admin != null ? admin.getName() : "System")
                .adminEmail(admin != null ? admin.getEmail() : null)
                .adminAvatar(admin != null ? admin.getAvatar() : null)
                .action(entry.getAction())
                .tableName(entry.getTableName())
                .recordId(entry.getRecordId())
                .oldValues(entry.getOldValues())
                .newValues(entry.getNewValues())
                .createdAt(entry.getCreatedAt())
                .build();
    }

    public static Map<String, Object> sanitizeMap(Map<String, Object> raw) {
        if (raw == null) {
            return null;
        }
        Map<String, Object> clean = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : raw.entrySet()) {
            String key = entry.getKey();
            if (key == null) {
                continue;
            }
            if (isSensitiveKey(key)) {
                clean.put(key, "[REDACTED]");
                continue;
            }
            clean.put(key, sanitizeValue(entry.getValue()));
        }
        return clean;
    }

    private static boolean isSensitiveKey(String key) {
        String normalized = key.replace("_", "").replace("-", "").toLowerCase(Locale.ROOT);
        for (String token : SENSITIVE_KEY_TOKENS) {
            if (normalized.contains(token)) {
                return true;
            }
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private static Object sanitizeValue(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof String || value instanceof Number || value instanceof Boolean) {
            return value;
        }
        if (value instanceof Enum<?> enumVal) {
            return enumVal.name();
        }
        if (value instanceof LocalDateTime || value instanceof LocalDate) {
            return value.toString();
        }
        if (value instanceof Map<?, ?> mapVal) {
            Map<String, Object> nested = new LinkedHashMap<>();
            for (Map.Entry<?, ?> nestedEntry : mapVal.entrySet()) {
                if (nestedEntry.getKey() != null) {
                    String nestedKey = nestedEntry.getKey().toString();
                    nested.put(nestedKey, isSensitiveKey(nestedKey) ? "[REDACTED]" : sanitizeValue(nestedEntry.getValue()));
                }
            }
            return nested;
        }
        if (value instanceof Collection<?> colVal) {
            List<Object> list = new ArrayList<>(colVal.size());
            for (Object item : colVal) {
                list.add(sanitizeValue(item));
            }
            return list;
        }
        return value.toString();
    }
}
