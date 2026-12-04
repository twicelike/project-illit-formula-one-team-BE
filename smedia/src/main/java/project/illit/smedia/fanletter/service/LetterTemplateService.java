package project.illit.smedia.fanletter.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import project.illit.smedia.audit.entity.AuditAction;
import project.illit.smedia.audit.service.AuditLogService;
import project.illit.smedia.common.exception.ResourceNotFoundException;
import project.illit.smedia.fanletter.dto.LetterTemplateRequest;
import project.illit.smedia.fanletter.dto.LetterTemplateResponse;
import project.illit.smedia.fanletter.entity.LetterTemplate;
import project.illit.smedia.fanletter.repository.LetterTemplateRepository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class LetterTemplateService {

    private final LetterTemplateRepository templateRepository;
    private AuditLogService auditLogService;

    public LetterTemplateService(LetterTemplateRepository templateRepository) {
        this.templateRepository = templateRepository;
    }

    @Autowired(required = false)
    public void setAuditLogService(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public List<LetterTemplateResponse> listActiveTemplates(boolean freeOnly) {
        List<LetterTemplate> templates = freeOnly
                ? templateRepository.findByIsActiveTrueAndIsPremiumFalseOrderByIdAsc()
                : templateRepository.findByIsActiveTrueOrderByIdAsc();
        return templates.stream().map(LetterTemplateResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<LetterTemplateResponse> listAllTemplatesForAdmin() {
        return templateRepository.findAllByOrderByIdAsc().stream()
                .map(LetterTemplateResponse::from)
                .toList();
    }

    @Transactional
    public LetterTemplateResponse createTemplate(LetterTemplateRequest request) {
        boolean premium = Boolean.TRUE.equals(request.isPremium());
        int price = request.price() != null ? request.price() : 0;
        boolean active = request.isActive() == null || request.isActive();

        LetterTemplate saved = templateRepository.save(LetterTemplate.builder()
                .imageUrl(request.imageUrl().trim())
                .isPremium(premium)
                .price(price)
                .isActive(active)
                .build());
        recordAudit(AuditAction.CREATE_LETTER_TEMPLATE, saved.getId(), null, templateSnapshot(saved));
        return LetterTemplateResponse.from(saved);
    }

    @Transactional
    public LetterTemplateResponse updateTemplate(Integer templateId, LetterTemplateRequest request) {
        LetterTemplate template = requireTemplate(templateId);
        Map<String, Object> before = templateSnapshot(template);
        template.setImageUrl(request.imageUrl().trim());
        if (request.isPremium() != null) {
            template.setIsPremium(request.isPremium());
        }
        if (request.price() != null) {
            template.setPrice(request.price());
        }
        if (request.isActive() != null) {
            template.setIsActive(request.isActive());
        }
        LetterTemplate saved = templateRepository.save(template);
        recordAudit(AuditAction.UPDATE_LETTER_TEMPLATE, saved.getId(), before, templateSnapshot(saved));
        return LetterTemplateResponse.from(saved);
    }

    @Transactional
    public LetterTemplateResponse updateTemplateStatus(Integer templateId, boolean active) {
        LetterTemplate template = requireTemplate(templateId);
        Map<String, Object> before = Map.of("isActive", Boolean.TRUE.equals(template.getIsActive()));
        template.setIsActive(active);
        LetterTemplate saved = templateRepository.save(template);
        recordAudit(AuditAction.UPDATE_LETTER_TEMPLATE_STATUS, saved.getId(), before, Map.of("isActive", active));
        return LetterTemplateResponse.from(saved);
    }

    @Transactional
    public void deleteTemplate(Integer templateId) {
        LetterTemplate template = requireTemplate(templateId);
        Map<String, Object> before = templateSnapshot(template);
        templateRepository.delete(template);
        recordAudit(AuditAction.DELETE_LETTER_TEMPLATE, templateId, before, null);
    }

    private void recordAudit(AuditAction action, Integer recordId, Map<String, Object> oldValues, Map<String, Object> newValues) {
        if (auditLogService != null) {
            auditLogService.record(action, "letter_template", recordId, oldValues, newValues);
        }
    }

    private Map<String, Object> templateSnapshot(LetterTemplate template) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("id", template.getId());
        snap.put("imageUrl", template.getImageUrl());
        snap.put("isPremium", template.getIsPremium());
        snap.put("price", template.getPrice());
        snap.put("isActive", template.getIsActive());
        return snap;
    }

    public LetterTemplate requireTemplate(Integer templateId) {
        return templateRepository.findById(templateId)
                .orElseThrow(() -> new ResourceNotFoundException("Letter template not found with id: " + templateId));
    }
}
