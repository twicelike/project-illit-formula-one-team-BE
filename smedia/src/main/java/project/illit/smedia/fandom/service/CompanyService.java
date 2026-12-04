package project.illit.smedia.fandom.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import project.illit.smedia.audit.entity.AuditAction;
import project.illit.smedia.audit.service.AuditLogService;
import project.illit.smedia.common.exception.ConflictException;
import project.illit.smedia.common.exception.ResourceNotFoundException;
import project.illit.smedia.fandom.dto.CompanyRequest;
import project.illit.smedia.fandom.dto.CompanyResponse;
import project.illit.smedia.fandom.entity.Company;
import project.illit.smedia.fandom.repository.CompanyRepository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class CompanyService {

    private final CompanyRepository companies;
    private AuditLogService auditLogService;

    public CompanyService(CompanyRepository companies) {
        this.companies = companies;
    }

    @Autowired(required = false)
    public void setAuditLogService(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public List<CompanyResponse> listAll() {
        return companies.findAll().stream()
                .map(CompanyResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public CompanyResponse fetchDetail(Integer companyId) {
        return CompanyResponse.from(requireCompany(companyId));
    }

    @Transactional
    public CompanyResponse registerCompany(CompanyRequest payload) {
        String normalizedName = payload.name().trim();
        if (companies.existsByNameIgnoreCase(normalizedName)) {
            throw new ConflictException("Entertainment company already exists: " + normalizedName);
        }
        Company entity = Company.builder()
                .name(normalizedName)
                .bio(payload.bio())
                .build();
        Company saved = companies.save(entity);
        recordAudit(AuditAction.CREATE_COMPANY, saved.getId(), null, companySnapshot(saved));
        return CompanyResponse.from(saved);
    }

    @Transactional
    public CompanyResponse editCompany(Integer companyId, CompanyRequest payload) {
        Company target = requireCompany(companyId);
        Map<String, Object> before = companySnapshot(target);
        String normalizedName = payload.name().trim();
        companies.findByNameIgnoreCase(normalizedName)
                .filter(found -> !found.getId().equals(companyId))
                .ifPresent(duplicate -> {
                    throw new ConflictException("Entertainment company already exists: " + normalizedName);
                });
        target.setName(normalizedName);
        target.setBio(payload.bio());
        Company saved = companies.save(target);
        recordAudit(AuditAction.UPDATE_COMPANY, saved.getId(), before, companySnapshot(saved));
        return CompanyResponse.from(saved);
    }

    @Transactional
    public void removeCompany(Integer companyId) {
        Company target = requireCompany(companyId);
        Map<String, Object> before = companySnapshot(target);
        companies.delete(target);
        recordAudit(AuditAction.DELETE_COMPANY, companyId, before, null);
    }

    private void recordAudit(AuditAction action, Integer recordId, Map<String, Object> oldValues, Map<String, Object> newValues) {
        if (auditLogService != null) {
            auditLogService.record(action, "company", recordId, oldValues, newValues);
        }
    }

    private Map<String, Object> companySnapshot(Company company) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("id", company.getId());
        snap.put("name", company.getName());
        snap.put("bio", company.getBio());
        return snap;
    }

    public Company requireCompany(Integer companyId) {
        return companies.findById(companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Entertainment company not found with id " + companyId));
    }
}
