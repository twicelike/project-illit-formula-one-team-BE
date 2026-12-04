package project.illit.smedia.audit.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditLogSummaryResponse {

    private long totalLogs;
    private long last24hCount;
    private long distinctTableCount;
    private List<String> availableTables;
    private List<String> availableActions;
    private Map<String, Long> countsByTable;
}
