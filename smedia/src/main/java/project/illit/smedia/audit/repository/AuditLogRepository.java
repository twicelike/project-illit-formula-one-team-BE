package project.illit.smedia.audit.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import project.illit.smedia.audit.entity.AuditLog;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long>, JpaSpecificationExecutor<AuditLog> {

    @Override
    @EntityGraph(attributePaths = {"admin"})
    Page<AuditLog> findAll(Specification<AuditLog> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"admin"})
    Optional<AuditLog> findWithAdminById(Long id);

    long countByCreatedAtAfter(LocalDateTime since);

    @Query("SELECT DISTINCT a.tableName FROM AuditLog a ORDER BY a.tableName ASC")
    List<String> findDistinctTableNames();

    @Query("SELECT DISTINCT a.action FROM AuditLog a ORDER BY a.action ASC")
    List<String> findDistinctActions();

    @Query("SELECT a.tableName, COUNT(a) FROM AuditLog a GROUP BY a.tableName ORDER BY COUNT(a) DESC")
    List<Object[]> countGroupedByTableName();
}
