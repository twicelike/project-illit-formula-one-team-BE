package project.illit.smedia.fandom.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import project.illit.smedia.audit.entity.AuditAction;
import project.illit.smedia.audit.service.AuditLogService;
import project.illit.smedia.common.dto.PageResponse;
import project.illit.smedia.common.exception.BadRequestException;
import project.illit.smedia.common.exception.ConflictException;
import project.illit.smedia.common.exception.ForbiddenException;
import project.illit.smedia.common.exception.ResourceNotFoundException;
import project.illit.smedia.fandom.dto.CreateFandomRequest;
import project.illit.smedia.fandom.dto.FandomDetailResponse;
import project.illit.smedia.fandom.dto.FandomMemberResponse;
import project.illit.smedia.fandom.dto.FandomSummaryResponse;
import project.illit.smedia.fandom.dto.MyCommunityResponse;
import project.illit.smedia.fandom.dto.NicknameAvailabilityResponse;
import project.illit.smedia.fandom.dto.UpdateFandomRequest;
import project.illit.smedia.fandom.entity.Company;
import project.illit.smedia.fandom.entity.FandomMember;
import project.illit.smedia.fandom.entity.FandomMemberRole;
import project.illit.smedia.fandom.entity.FandomStatus;
import project.illit.smedia.fandom.entity.OfficialFandom;
import project.illit.smedia.fandom.repository.FandomMemberRepository;
import project.illit.smedia.fandom.repository.OfficialFandomRepository;
import project.illit.smedia.user.dto.ArtistProfileResponse;
import project.illit.smedia.user.entity.ArtistProfile;
import project.illit.smedia.user.entity.MemberProfile;
import project.illit.smedia.user.entity.RoleName;
import project.illit.smedia.user.entity.User;
import project.illit.smedia.user.repository.ArtistProfileRepository;
import project.illit.smedia.user.repository.MemberProfileRepository;
import project.illit.smedia.user.repository.UserRepository;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class FandomService {

    private final OfficialFandomRepository fandomRepository;
    private final FandomMemberRepository fandomMemberRepository;
    private final CompanyService companyService;
    private final UserRepository userRepository;
    private final MemberProfileRepository memberProfileRepository;
    private final ArtistProfileRepository artistProfileRepository;
    private AuditLogService auditLogService;

    public FandomService(
            OfficialFandomRepository fandomRepository,
            FandomMemberRepository fandomMemberRepository,
            CompanyService companyService,
            UserRepository userRepository,
            MemberProfileRepository memberProfileRepository,
            ArtistProfileRepository artistProfileRepository
    ) {
        this.fandomRepository = fandomRepository;
        this.fandomMemberRepository = fandomMemberRepository;
        this.companyService = companyService;
        this.userRepository = userRepository;
        this.memberProfileRepository = memberProfileRepository;
        this.artistProfileRepository = artistProfileRepository;
    }

    @Autowired(required = false)
    public void setAuditLogService(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public PageResponse<FandomSummaryResponse> discoverFandoms(
            Integer companyId,
            String keyword,
            Integer currentUserId,
            Pageable pageable
    ) {
        Page<OfficialFandom> page = queryFandoms(FandomStatus.ACTIVE.name(), companyId, keyword, pageable);
        return buildSummaryPage(page, currentUserId);
    }

    @Transactional(readOnly = true)
    public PageResponse<FandomSummaryResponse> listFandomsForAdmin(
            String status,
            Integer companyId,
            String keyword,
            Pageable pageable
    ) {
        String normalizedStatus = (status != null && !status.isBlank())
                ? FandomStatus.fromString(status).name()
                : null;
        Page<OfficialFandom> page = queryFandoms(normalizedStatus, companyId, keyword, pageable);
        return buildSummaryPage(page, null);
    }

    @Transactional(readOnly = true)
    public FandomDetailResponse getFandomDetail(Integer fandomId, Integer currentUserId, boolean includeInactive) {
        OfficialFandom fandom = requireFandom(fandomId);
        if (!includeInactive && !FandomStatus.ACTIVE.name().equalsIgnoreCase(fandom.getStatus())) {
            throw new ResourceNotFoundException("Fandom not found with id: " + fandomId);
        }

        long memberCount = fandomMemberRepository.countByFandom_Id(fandomId);
        List<ArtistProfileResponse> artists = loadArtistLineup(fandomId);
        Optional<FandomMember> myMembership = currentUserId != null
                ? fandomMemberRepository.findByFandom_IdAndUser_Id(fandomId, currentUserId)
                : Optional.empty();
        String myRole = myMembership.map(FandomMember::getRole).orElse(null);
        String myNickname = myMembership.map(FandomMember::getNickname).orElse(null);

        return FandomDetailResponse.from(fandom, memberCount, artists, myRole, myNickname);
    }

    @Transactional(readOnly = true)
    public List<ArtistProfileResponse> getFandomArtists(Integer fandomId, boolean includeInactive) {
        OfficialFandom fandom = requireFandom(fandomId);
        if (!includeInactive && !FandomStatus.ACTIVE.name().equalsIgnoreCase(fandom.getStatus())) {
            throw new ResourceNotFoundException("Fandom not found with id: " + fandomId);
        }
        return loadArtistLineup(fandomId);
    }

    @Transactional(readOnly = true)
    public PageResponse<MyCommunityResponse> getMyCommunities(Integer userId, Pageable pageable) {
        Page<FandomMember> memberships = fandomMemberRepository
                .findByUser_IdAndFandom_StatusIgnoreCaseOrderByJoinedAtDesc(
                        userId,
                        FandomStatus.ACTIVE.name(),
                        pageable
                );

        List<Integer> fandomIds = memberships.getContent().stream()
                .map(m -> m.getFandom().getId())
                .toList();

        Map<Integer, Long> memberCounts = loadMemberCounts(fandomIds);
        Map<Integer, Long> artistCounts = loadArtistCounts(fandomIds);

        Page<MyCommunityResponse> mapped = memberships.map(m -> {
            Integer fid = m.getFandom().getId();
            return MyCommunityResponse.from(
                    m,
                    memberCounts.getOrDefault(fid, 0L),
                    artistCounts.getOrDefault(fid, 0L)
            );
        });
        return PageResponse.from(mapped);
    }

    @Transactional(readOnly = true)
    public PageResponse<FandomMemberResponse> listFandomMembers(
            Integer fandomId,
            String roleFilter,
            boolean includeInactive,
            Pageable pageable
    ) {
        return listFandomMembers(fandomId, roleFilter, null, includeInactive, pageable);
    }

    @Transactional(readOnly = true)
    public PageResponse<FandomMemberResponse> listFandomMembers(
            Integer fandomId,
            String roleFilter,
            Integer currentUserId,
            boolean isAdmin,
            Pageable pageable
    ) {
        OfficialFandom fandom = requireFandom(fandomId);
        if (!isAdmin && !FandomStatus.ACTIVE.name().equalsIgnoreCase(fandom.getStatus())) {
            throw new ResourceNotFoundException("Fandom not found with id: " + fandomId);
        }

        if (!isAdmin) {
            boolean isCommunityStaff = currentUserId != null
                    && fandomMemberRepository.findByFandom_IdAndUser_Id(fandomId, currentUserId)
                            .map(m -> FandomMemberRole.MODERATOR.name().equalsIgnoreCase(m.getRole())
                                    || FandomMemberRole.ARTIST.name().equalsIgnoreCase(m.getRole()))
                            .orElse(false);
            if (!isCommunityStaff) {
                throw new ForbiddenException("Only administrators or community staff can view the member directory");
            }
        }

        Page<FandomMember> page;
        if (roleFilter != null && !roleFilter.isBlank()) {
            String normalizedRole = FandomMemberRole.fromString(roleFilter).name();
            page = fandomMemberRepository.findByFandom_IdAndRoleIgnoreCase(fandomId, normalizedRole, pageable);
        } else {
            page = fandomMemberRepository.findByFandom_Id(fandomId, pageable);
        }

        return PageResponse.from(page.map(FandomMemberResponse::from));
    }

    @Transactional(readOnly = true)
    public NicknameAvailabilityResponse checkNicknameAvailability(Integer fandomId, Integer userId, String rawNickname) {
        OfficialFandom fandom = requireFandom(fandomId);
        if (!FandomStatus.ACTIVE.name().equalsIgnoreCase(fandom.getStatus())) {
            throw new ResourceNotFoundException("Fandom not found with id: " + fandomId);
        }
        String normalized = normalizeNicknameOrNull(rawNickname);
        if (normalized == null || normalized.length() < 2 || normalized.length() > 30) {
            return new NicknameAvailabilityResponse(false, normalized, "Nickname must be between 2 and 30 characters");
        }
        if (containsControlChars(normalized)) {
            return new NicknameAvailabilityResponse(false, normalized, "Nickname contains invalid characters");
        }
        int excludeId = userId != null ? userId : -1;
        if (fandomMemberRepository.existsByFandom_IdAndNicknameIgnoreCaseAndUser_IdNot(fandomId, normalized, excludeId)) {
            return new NicknameAvailabilityResponse(false, normalized, "This nickname is already taken in " + fandom.getName());
        }
        if (matchesAnotherArtistStageName(fandomId, excludeId, normalized)) {
            return new NicknameAvailabilityResponse(false, normalized, "Cannot use an official artist stage name in this community");
        }
        return new NicknameAvailabilityResponse(true, normalized, null);
    }

    @Transactional
    public FandomMemberResponse joinFandom(Integer fandomId, Integer userId) {
        return joinFandom(fandomId, userId, null);
    }

    @Transactional
    public FandomMemberResponse joinFandom(Integer fandomId, Integer userId, String rawNickname) {
        OfficialFandom fandom = requireFandom(fandomId);
        if (!FandomStatus.ACTIVE.name().equalsIgnoreCase(fandom.getStatus())) {
            throw new BadRequestException("Cannot join a fandom that is not active");
        }
        if (fandomMemberRepository.existsByFandom_IdAndUser_Id(fandomId, userId)) {
            throw new ConflictException("You have already joined this fandom");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        String resolvedNickname = null;
        if (rawNickname != null && !rawNickname.isBlank()) {
            resolvedNickname = validateCommunityNickname(fandomId, userId, rawNickname);
        }

        String initialRole = resolveInitialJoinRole(userId);

        FandomMember membership = FandomMember.builder()
                .fandom(fandom)
                .user(user)
                .role(initialRole)
                .nickname(resolvedNickname)
                .build();

        return FandomMemberResponse.from(fandomMemberRepository.save(membership));
    }

    @Transactional
    public FandomMemberResponse updateMyNickname(Integer fandomId, Integer userId, String rawNickname) {
        OfficialFandom fandom = requireFandom(fandomId);
        if (!FandomStatus.ACTIVE.name().equalsIgnoreCase(fandom.getStatus())) {
            throw new BadRequestException("Cannot update nickname in an inactive fandom");
        }
        FandomMember membership = fandomMemberRepository.findByFandom_IdAndUser_Id(fandomId, userId)
                .orElseThrow(() -> new ForbiddenException("You must join this fandom before setting a community nickname"));

        String validated = validateCommunityNickname(fandomId, userId, rawNickname);
        membership.setNickname(validated);
        return FandomMemberResponse.from(fandomMemberRepository.save(membership));
    }

    private String validateCommunityNickname(Integer fandomId, Integer userId, String rawNickname) {
        String normalized = normalizeNicknameOrNull(rawNickname);
        if (normalized == null || normalized.length() < 2 || normalized.length() > 30) {
            throw new BadRequestException("Community nickname must be between 2 and 30 characters");
        }
        if (containsControlChars(normalized)) {
            throw new BadRequestException("Community nickname contains invalid characters");
        }
        int excludeId = userId != null ? userId : -1;
        if (fandomMemberRepository.existsByFandom_IdAndNicknameIgnoreCaseAndUser_IdNot(fandomId, normalized, excludeId)) {
            throw new ConflictException("This nickname is already taken in this community");
        }
        if (matchesAnotherArtistStageName(fandomId, excludeId, normalized)) {
            throw new BadRequestException("Cannot use an official artist stage name as your community nickname");
        }
        return normalized;
    }

    private boolean matchesAnotherArtistStageName(Integer fandomId, int excludeUserId, String candidate) {
        List<Integer> artistUserIds = fandomMemberRepository.findArtistUserIdsByFandomId(fandomId);
        if (artistUserIds == null || artistUserIds.isEmpty()) {
            return false;
        }
        for (ArtistProfile ap : artistProfileRepository.findWithDetailsByUserIdInOrderByStageNameAsc(artistUserIds)) {
            if (ap.getUserId() != null && ap.getUserId().equals(excludeUserId)) {
                continue;
            }
            if (ap.getStageName() != null && ap.getStageName().trim().equalsIgnoreCase(candidate)) {
                return true;
            }
        }
        return false;
    }

    private String normalizeNicknameOrNull(String raw) {
        if (raw == null) {
            return null;
        }
        String collapsed = raw.trim().replaceAll("\\s+", " ");
        return collapsed.isEmpty() ? null : collapsed;
    }

    private boolean containsControlChars(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (Character.isISOControl(value.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    @Transactional
    public void leaveFandom(Integer fandomId, Integer userId) {
        FandomMember membership = fandomMemberRepository.findByFandom_IdAndUser_Id(fandomId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("You are not a member of this fandom"));

        if (FandomMemberRole.ARTIST.name().equalsIgnoreCase(membership.getRole())) {
            throw new BadRequestException("Official artists cannot self-leave their fandom; please contact an administrator");
        }

        fandomMemberRepository.delete(membership);
    }

    @Transactional
    public FandomSummaryResponse createFandom(CreateFandomRequest request) {
        String cleanName = request.name().trim();
        if (fandomRepository.existsByNameIgnoreCase(cleanName)) {
            throw new ConflictException("Fandom already exists with name: " + cleanName);
        }

        Company company = companyService.requireCompany(request.companyId());
        FandomStatus status = FandomStatus.fromString(request.status());

        OfficialFandom entity = OfficialFandom.builder()
                .company(company)
                .name(cleanName)
                .bannerUrl(request.bannerUrl() != null ? request.bannerUrl().trim() : null)
                .status(status.name())
                .build();

        OfficialFandom saved = fandomRepository.save(entity);
        recordAudit(AuditAction.CREATE_FANDOM, "official_fandom", saved.getId(), null, fandomSnapshot(saved));
        return FandomSummaryResponse.from(saved, 0L, 0L, null);
    }

    @Transactional
    public FandomSummaryResponse updateFandom(Integer fandomId, UpdateFandomRequest request) {
        OfficialFandom fandom = requireFandom(fandomId);
        Map<String, Object> before = fandomSnapshot(fandom);
        String cleanName = request.name().trim();

        fandomRepository.findByNameIgnoreCase(cleanName)
                .filter(existing -> !existing.getId().equals(fandomId))
                .ifPresent(duplicate -> {
                    throw new ConflictException("Fandom already exists with name: " + cleanName);
                });

        Company company = companyService.requireCompany(request.companyId());
        FandomStatus status = FandomStatus.fromString(request.status());

        fandom.setCompany(company);
        fandom.setName(cleanName);
        fandom.setBannerUrl(request.bannerUrl() != null ? request.bannerUrl().trim() : null);
        fandom.setStatus(status.name());

        OfficialFandom saved = fandomRepository.save(fandom);
        recordAudit(AuditAction.UPDATE_FANDOM, "official_fandom", saved.getId(), before, fandomSnapshot(saved));
        long memberCount = fandomMemberRepository.countByFandom_Id(fandomId);
        long artistCount = fandomMemberRepository.countByFandom_IdAndRoleIgnoreCase(fandomId, FandomMemberRole.ARTIST.name());
        return FandomSummaryResponse.from(saved, memberCount, artistCount, null);
    }

    @Transactional
    public FandomSummaryResponse updateFandomStatus(Integer fandomId, String statusValue) {
        OfficialFandom fandom = requireFandom(fandomId);
        String previousStatus = fandom.getStatus();
        FandomStatus status = FandomStatus.fromString(statusValue);
        fandom.setStatus(status.name());

        OfficialFandom saved = fandomRepository.save(fandom);
        recordAudit(
                AuditAction.UPDATE_FANDOM_STATUS,
                "official_fandom",
                saved.getId(),
                Map.of("status", previousStatus != null ? previousStatus : ""),
                Map.of("status", saved.getStatus())
        );
        long memberCount = fandomMemberRepository.countByFandom_Id(fandomId);
        long artistCount = fandomMemberRepository.countByFandom_IdAndRoleIgnoreCase(fandomId, FandomMemberRole.ARTIST.name());
        return FandomSummaryResponse.from(saved, memberCount, artistCount, null);
    }

    @Transactional
    public void deleteFandom(Integer fandomId) {
        OfficialFandom fandom = requireFandom(fandomId);
        Map<String, Object> before = fandomSnapshot(fandom);
        fandomRepository.delete(fandom);
        recordAudit(AuditAction.DELETE_FANDOM, "official_fandom", fandomId, before, null);
    }

    @Transactional
    public FandomMemberResponse assignArtistToFandom(Integer fandomId, Integer artistUserId) {
        OfficialFandom fandom = requireFandom(fandomId);
        User artistUser = userRepository.findById(artistUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + artistUserId));

        boolean hasArtistSystemRole = artistUser.getRole() != null
                && RoleName.ARTIST.name().equalsIgnoreCase(artistUser.getRole().getName());
        if (!hasArtistSystemRole || !artistProfileRepository.existsById(artistUserId)) {
            throw new BadRequestException("Target user is not a registered artist account");
        }

        Optional<FandomMember> existingOpt = fandomMemberRepository.findByFandom_IdAndUser_Id(fandomId, artistUserId);
        if (existingOpt.isPresent()) {
            FandomMember existing = existingOpt.get();
            if (FandomMemberRole.ARTIST.name().equalsIgnoreCase(existing.getRole())) {
                throw new ConflictException("Artist is already assigned to this fandom");
            }
            String previousRole = existing.getRole();
            existing.setRole(FandomMemberRole.ARTIST.name());
            FandomMember saved = fandomMemberRepository.save(existing);
            recordAudit(
                    AuditAction.ASSIGN_ARTIST_TO_FANDOM,
                    "fandom_member",
                    fandomId,
                    memberSnapshot(fandomId, artistUserId, previousRole),
                    memberSnapshot(fandomId, artistUserId, saved.getRole())
            );
            return FandomMemberResponse.from(saved);
        }

        FandomMember membership = FandomMember.builder()
                .fandom(fandom)
                .user(artistUser)
                .role(FandomMemberRole.ARTIST.name())
                .build();
        FandomMember saved = fandomMemberRepository.save(membership);
        recordAudit(
                AuditAction.ASSIGN_ARTIST_TO_FANDOM,
                "fandom_member",
                fandomId,
                null,
                memberSnapshot(fandomId, artistUserId, saved.getRole())
        );
        return FandomMemberResponse.from(saved);
    }

    @Transactional
    public void removeArtistFromFandom(Integer fandomId, Integer artistUserId) {
        FandomMember membership = fandomMemberRepository.findByFandom_IdAndUser_Id(fandomId, artistUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Artist membership not found in this fandom"));

        if (!FandomMemberRole.ARTIST.name().equalsIgnoreCase(membership.getRole())) {
            throw new BadRequestException("Target user does not hold ARTIST role in this fandom");
        }

        Map<String, Object> before = memberSnapshot(fandomId, artistUserId, membership.getRole());
        fandomMemberRepository.delete(membership);
        recordAudit(AuditAction.REMOVE_ARTIST_FROM_FANDOM, "fandom_member", fandomId, before, null);
    }

    @Transactional
    public FandomMemberResponse updateMemberRole(Integer fandomId, Integer targetUserId, String roleValue) {
        FandomMemberRole newRole = FandomMemberRole.fromString(roleValue);
        FandomMember membership = fandomMemberRepository.findByFandom_IdAndUser_Id(fandomId, targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Member not found in fandom"));

        if (newRole == FandomMemberRole.ARTIST && !artistProfileRepository.existsById(targetUserId)) {
            throw new BadRequestException("Cannot assign ARTIST fandom role to a user without an artist profile");
        }

        String previousRole = membership.getRole();
        membership.setRole(newRole.name());
        FandomMember saved = fandomMemberRepository.save(membership);
        recordAudit(
                AuditAction.UPDATE_FANDOM_MEMBER_ROLE,
                "fandom_member",
                fandomId,
                memberSnapshot(fandomId, targetUserId, previousRole),
                memberSnapshot(fandomId, targetUserId, saved.getRole())
        );
        return FandomMemberResponse.from(saved);
    }

    @Transactional
    public void removeMember(Integer fandomId, Integer targetUserId) {
        FandomMember membership = fandomMemberRepository.findByFandom_IdAndUser_Id(fandomId, targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Member not found in fandom"));
        Map<String, Object> before = memberSnapshot(fandomId, targetUserId, membership.getRole());
        fandomMemberRepository.delete(membership);
        recordAudit(AuditAction.REMOVE_FANDOM_MEMBER, "fandom_member", fandomId, before, null);
    }

    private void recordAudit(AuditAction action, String tableName, Integer recordId, Map<String, Object> oldValues, Map<String, Object> newValues) {
        if (auditLogService != null) {
            auditLogService.record(action, tableName, recordId, oldValues, newValues);
        }
    }

    private Map<String, Object> fandomSnapshot(OfficialFandom fandom) {
        Map<String, Object> snap = new java.util.LinkedHashMap<>();
        snap.put("id", fandom.getId());
        snap.put("name", fandom.getName());
        snap.put("companyId", fandom.getCompany() != null ? fandom.getCompany().getId() : null);
        snap.put("bannerUrl", fandom.getBannerUrl());
        snap.put("status", fandom.getStatus());
        return snap;
    }

    private Map<String, Object> memberSnapshot(Integer fandomId, Integer userId, String role) {
        Map<String, Object> snap = new java.util.LinkedHashMap<>();
        snap.put("fandomId", fandomId);
        snap.put("userId", userId);
        snap.put("role", role);
        return snap;
    }

    public OfficialFandom requireFandom(Integer fandomId) {
        return fandomRepository.findWithCompanyById(fandomId)
                .orElseThrow(() -> new ResourceNotFoundException("Fandom not found with id: " + fandomId));
    }

    private Page<OfficialFandom> queryFandoms(String status, Integer companyId, String keyword, Pageable pageable) {
        boolean hasStatus = status != null && !status.isBlank();
        boolean hasCompany = companyId != null;
        boolean hasKeyword = keyword != null && !keyword.isBlank();
        String trimmedKeyword = hasKeyword ? keyword.trim() : null;

        if (hasStatus && hasCompany && hasKeyword) {
            return fandomRepository.findByStatusIgnoreCaseAndCompany_IdAndNameContainingIgnoreCase(
                    status, companyId, trimmedKeyword, pageable
            );
        }
        if (hasStatus && hasCompany) {
            return fandomRepository.findByStatusIgnoreCaseAndCompany_Id(status, companyId, pageable);
        }
        if (hasStatus && hasKeyword) {
            return fandomRepository.findByStatusIgnoreCaseAndNameContainingIgnoreCase(status, trimmedKeyword, pageable);
        }
        if (hasCompany && hasKeyword) {
            return fandomRepository.findByCompany_IdAndNameContainingIgnoreCase(companyId, trimmedKeyword, pageable);
        }
        if (hasStatus) {
            return fandomRepository.findByStatusIgnoreCase(status, pageable);
        }
        if (hasCompany) {
            return fandomRepository.findByCompany_Id(companyId, pageable);
        }
        if (hasKeyword) {
            return fandomRepository.findByNameContainingIgnoreCase(trimmedKeyword, pageable);
        }
        return fandomRepository.findAll(pageable);
    }

    public PageResponse<FandomSummaryResponse> buildSummaryPage(Page<OfficialFandom> page, Integer currentUserId) {
        List<Integer> fandomIds = page.getContent().stream()
                .map(OfficialFandom::getId)
                .toList();

        Map<Integer, Long> memberCounts = loadMemberCounts(fandomIds);
        Map<Integer, Long> artistCounts = loadArtistCounts(fandomIds);
        Map<Integer, FandomMember> membershipsByFandom = loadUserMemberships(currentUserId, fandomIds);

        Page<FandomSummaryResponse> mapped = page.map(fandom -> {
            Integer fid = fandom.getId();
            FandomMember fm = membershipsByFandom.get(fid);
            return FandomSummaryResponse.from(
                    fandom,
                    memberCounts.getOrDefault(fid, 0L),
                    artistCounts.getOrDefault(fid, 0L),
                    fm != null ? fm.getRole() : null,
                    fm != null ? fm.getNickname() : null
            );
        });
        return PageResponse.from(mapped);
    }

    private List<ArtistProfileResponse> loadArtistLineup(Integer fandomId) {
        List<Integer> artistUserIds = fandomMemberRepository.findArtistUserIdsByFandomId(fandomId);
        if (artistUserIds.isEmpty()) {
            return List.of();
        }
        return artistProfileRepository.findWithDetailsByUserIdInOrderByStageNameAsc(artistUserIds).stream()
                .map(ArtistProfileResponse::from)
                .toList();
    }

    private String resolveMyRole(Integer fandomId, Integer currentUserId) {
        if (currentUserId == null) {
            return null;
        }
        return fandomMemberRepository.findByFandom_IdAndUser_Id(fandomId, currentUserId)
                .map(FandomMember::getRole)
                .orElse(null);
    }

    private String resolveInitialJoinRole(Integer userId) {
        return memberProfileRepository.findById(userId)
                .map(MemberProfile::getMembershipTier)
                .filter(tier -> "VIP".equalsIgnoreCase(tier))
                .map(ignored -> FandomMemberRole.VIP_MEMBER.name())
                .orElse(FandomMemberRole.MEMBER.name());
    }

    private Map<Integer, Long> loadMemberCounts(List<Integer> fandomIds) {
        if (fandomIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Integer, Long> counts = new HashMap<>();
        for (Object[] row : fandomMemberRepository.countMembersGroupedByFandomId(fandomIds)) {
            counts.put((Integer) row[0], ((Number) row[1]).longValue());
        }
        return counts;
    }

    private Map<Integer, Long> loadArtistCounts(List<Integer> fandomIds) {
        if (fandomIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Integer, Long> counts = new HashMap<>();
        for (Object[] row : fandomMemberRepository.countArtistsGroupedByFandomId(fandomIds)) {
            counts.put((Integer) row[0], ((Number) row[1]).longValue());
        }
        return counts;
    }

    private Map<Integer, FandomMember> loadUserMemberships(Integer currentUserId, List<Integer> fandomIds) {
        if (currentUserId == null || fandomIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Integer, FandomMember> map = new HashMap<>();
        for (FandomMember member : fandomMemberRepository.findByUserIdAndFandomIdIn(currentUserId, fandomIds)) {
            map.put(member.getFandom().getId(), member);
        }
        return map;
    }
}
