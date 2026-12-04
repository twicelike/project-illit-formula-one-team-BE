package project.illit.smedia.audit.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import project.illit.smedia.audit.dto.AuditLogResponse;
import project.illit.smedia.audit.entity.AuditAction;
import project.illit.smedia.audit.entity.AuditLog;
import project.illit.smedia.audit.repository.AuditLogRepository;
import project.illit.smedia.common.dto.PageResponse;
import project.illit.smedia.common.exception.ResourceNotFoundException;
import project.illit.smedia.common.security.CustomUserDetails;
import project.illit.smedia.fandom.entity.OfficialFandom;
import project.illit.smedia.fandom.repository.FandomMemberRepository;
import project.illit.smedia.fandom.service.FandomService;
import project.illit.smedia.interaction.repository.CommentRepository;
import project.illit.smedia.interaction.repository.ReactionRepository;
import project.illit.smedia.post.entity.Post;
import project.illit.smedia.post.repository.MediaRepository;
import project.illit.smedia.post.repository.PostRepository;
import project.illit.smedia.post.service.PostService;
import project.illit.smedia.user.entity.Role;
import project.illit.smedia.user.entity.User;
import project.illit.smedia.user.repository.ArtistProfileRepository;
import project.illit.smedia.user.repository.MemberProfileRepository;
import project.illit.smedia.user.repository.UserRepository;
import project.illit.smedia.user.service.UserProfileService;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditLogServiceTest {

    @Mock
    private AuditLogRepository auditLogRepository;
    @Mock
    private UserRepository userRepository;

    private AuditLogService auditLogService;
    private User adminUser;

    @BeforeEach
    void setUp() {
        auditLogService = new AuditLogService(auditLogRepository, userRepository);
        adminUser = User.builder()
                .id(1)
                .email("admin@weverse.local")
                .name("Platform Admin")
                .password("encoded-secret")
                .role(Role.builder().id(1).name("ADMIN").build())
                .isActive(true)
                .tokenVersion(0)
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void record_resolvesAdminFromSecurityContextAndRedactsSensitiveFields() {
        CustomUserDetails details = new CustomUserDetails(adminUser);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities())
        );

        when(userRepository.findById(1)).thenReturn(Optional.of(adminUser));
        when(auditLogRepository.save(any(AuditLog.class))).thenAnswer(inv -> inv.getArgument(0));

        Map<String, Object> newValues = new LinkedHashMap<>();
        newValues.put("email", "yunah@belift.kr");
        newValues.put("password", "PlainSecret123!");
        newValues.put("access_token", "jwt-abc");
        newValues.put("stageName", "YUNAH");

        auditLogService.record(AuditAction.CREATE_ARTIST_ACCOUNT, "artist_profile", 10, null, newValues);

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        AuditLog saved = captor.getValue();

        assertThat(saved.getAdmin()).isEqualTo(adminUser);
        assertThat(saved.getAction()).isEqualTo("CREATE_ARTIST_ACCOUNT");
        assertThat(saved.getTableName()).isEqualTo("artist_profile");
        assertThat(saved.getRecordId()).isEqualTo(10);
        assertThat(saved.getNewValues()).containsEntry("email", "yunah@belift.kr");
        assertThat(saved.getNewValues()).containsEntry("stageName", "YUNAH");
        assertThat(saved.getNewValues()).containsEntry("password", "[REDACTED]");
        assertThat(saved.getNewValues()).containsEntry("access_token", "[REDACTED]");
    }

    @Test
    void searchAuditLogs_returnsPagedDtosAndGetDetailThrowsOnMissingId() {
        AuditLog logEntry = AuditLog.builder()
                .id(99L)
                .admin(adminUser)
                .action("UPDATE_POST_STATUS")
                .tableName("post")
                .recordId(42)
                .oldValues(Map.of("status", "PUBLISHED"))
                .newValues(Map.of("status", "HIDDEN"))
                .createdAt(LocalDateTime.now())
                .build();

        Page<AuditLog> page = new PageImpl<>(List.of(logEntry));
        when(auditLogRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(page);
        when(auditLogRepository.findWithAdminById(404L)).thenReturn(Optional.empty());

        PageResponse<AuditLogResponse> result = auditLogService.searchAuditLogs(
                "UPDATE_POST_STATUS", "post", 1, 42, "admin", null, null, PageRequest.of(0, 20)
        );

        assertThat(result.getItems()).hasSize(1);
        assertThat(result.getItems().get(0).getAdminEmail()).isEqualTo("admin@weverse.local");
        assertThat(result.getItems().get(0).getNewValues()).containsEntry("status", "HIDDEN");

        assertThatThrownBy(() -> auditLogService.getAuditLogDetail(404L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void adminServices_recordAuditLogsViaSetterInjection() {
        UserProfileService userProfileService = new UserProfileService(
                userRepository,
                mock(MemberProfileRepository.class),
                mock(ArtistProfileRepository.class),
                new BCryptPasswordEncoder()
        );
        AuditLogService spyAuditService = mock(AuditLogService.class);
        userProfileService.setAuditLogService(spyAuditService);

        User fan = User.builder()
                .id(7)
                .email("fan@test.com")
                .name("Fan")
                .role(Role.builder().id(3).name("FAN").build())
                .isActive(true)
                .tokenVersion(0)
                .build();
        when(userRepository.findById(7)).thenReturn(Optional.of(fan));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        userProfileService.updateUserStatus(1, 7, false);

        verify(spyAuditService).recordForAdmin(
                org.mockito.ArgumentMatchers.eq(1),
                org.mockito.ArgumentMatchers.eq(AuditAction.UPDATE_USER_STATUS),
                org.mockito.ArgumentMatchers.eq("user"),
                org.mockito.ArgumentMatchers.eq(7),
                any(),
                any()
        );

        PostRepository postRepo = mock(PostRepository.class);
        MediaRepository mediaRepo = mock(MediaRepository.class);
        PostService postService = new PostService(
                postRepo,
                mediaRepo,
                mock(FandomService.class),
                mock(FandomMemberRepository.class),
                userRepository,
                mock(ArtistProfileRepository.class),
                mock(CommentRepository.class),
                mock(ReactionRepository.class)
        );
        postService.setAuditLogService(spyAuditService);

        Post post = Post.builder()
                .id(55)
                .user(fan)
                .fandom(OfficialFandom.builder().id(1).name("ILLIT").status("ACTIVE").build())
                .content("Spam post")
                .status("PUBLISHED")
                .isArtistPost(false)
                .build();
        when(postRepo.findWithDetailsById(55)).thenReturn(Optional.of(post));
        when(postRepo.save(any(Post.class))).thenAnswer(inv -> inv.getArgument(0));
        when(mediaRepo.findByTargetTypeAndTargetIdInAndStatusIgnoreCaseOrderByIdAsc(any(), any(), any())).thenReturn(List.of());

        postService.updatePostStatus(55, "HIDDEN");

        verify(spyAuditService).record(
                org.mockito.ArgumentMatchers.eq(AuditAction.UPDATE_POST_STATUS),
                org.mockito.ArgumentMatchers.eq("post"),
                org.mockito.ArgumentMatchers.eq(55),
                any(),
                any()
        );
    }
}
