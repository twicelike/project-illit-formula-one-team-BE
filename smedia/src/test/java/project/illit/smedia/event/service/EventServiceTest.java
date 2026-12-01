package project.illit.smedia.event.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import project.illit.smedia.common.exception.BadRequestException;
import project.illit.smedia.common.exception.ConflictException;
import project.illit.smedia.event.dto.EventApplicationResponse;
import project.illit.smedia.event.entity.Event;
import project.illit.smedia.event.entity.EventApplication;
import project.illit.smedia.event.repository.EventApplicationRepository;
import project.illit.smedia.event.repository.EventRepository;
import project.illit.smedia.fandom.repository.OfficialFandomRepository;
import project.illit.smedia.user.entity.User;
import project.illit.smedia.user.repository.UserRepository;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventServiceTest {

    @Mock
    private EventRepository eventRepo;
    @Mock
    private EventApplicationRepository appRepo;
    @Mock
    private OfficialFandomRepository fandomRepo;
    @Mock
    private UserRepository userRepo;
    @Mock
    private JdbcTemplate jdbcTemplate;

    private EventService eventService;
    private User fan;
    private Event activeEvent;

    @BeforeEach
    void setUp() {
        eventService = new EventService(eventRepo, appRepo, fandomRepo, userRepo, jdbcTemplate);
        fan = User.builder().id(10).name("GLLIT_Global").build();
        activeEvent = Event.builder()
                .id(1)
                .type("FANSIGN")
                .title("ILLIT Fansign")
                .applyStartTime(LocalDateTime.now().minusDays(1))
                .applyEndTime(LocalDateTime.now().plusDays(5))
                .capacity(2)
                .build();
    }

    @Test
    void registerForEvent_usesPessimisticLockAndCreatesApplication() {
        when(eventRepo.findByIdForUpdate(1)).thenReturn(Optional.of(activeEvent));
        when(userRepo.findById(10)).thenReturn(Optional.of(fan));
        when(appRepo.existsByEvent_IdAndUser_Id(1, 10)).thenReturn(false);
        when(appRepo.countActiveByEventId(1)).thenReturn(1L);
        when(appRepo.existsByTicketCode(any())).thenReturn(false);
        when(appRepo.save(any(EventApplication.class))).thenAnswer(inv -> {
            EventApplication a = inv.getArgument(0);
            a.setId(55);
            return a;
        });

        EventApplicationResponse res = eventService.registerForEvent(1, 10);

        verify(eventRepo).findByIdForUpdate(1);
        assertThat(res.id()).isEqualTo(55);
        assertThat(res.ticketCode()).startsWith("WEV-");
    }

    @Test
    void registerForEvent_whenCapacityFullOrConcurrentDuplicate_rejectsAppropriately() {
        when(eventRepo.findByIdForUpdate(1)).thenReturn(Optional.of(activeEvent));
        when(userRepo.findById(10)).thenReturn(Optional.of(fan));
        when(appRepo.existsByEvent_IdAndUser_Id(1, 10)).thenReturn(false);
        when(appRepo.countActiveByEventId(1)).thenReturn(2L);

        assertThatThrownBy(() -> eventService.registerForEvent(1, 10))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("claimed");

        when(appRepo.countActiveByEventId(1)).thenReturn(1L);
        when(appRepo.existsByTicketCode(any())).thenReturn(false);
        when(appRepo.save(any(EventApplication.class))).thenThrow(new DataIntegrityViolationException("duplicate"));

        assertThatThrownBy(() -> eventService.registerForEvent(1, 10))
                .isInstanceOf(ConflictException.class);
    }
}
