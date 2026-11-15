package com.smartfootball.training;

import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TrainingReportingTest {
    @Mock TrainingSessionRepository sessions;
    @Mock AttendanceRepository attendance;
    @Mock TrainingDirectoryClient directory;
    @InjectMocks TrainingService service;

    @Test void refusesOversizedAttendanceExportsBeforeRenderingAndLimitsTheDatabaseRead() {
        UUID id=UUID.randomUUID();
        when(sessions.findById(id)).thenReturn(Optional.of(new TrainingSession()));
        when(attendance.findBySessionIdOrderByPlayerId(eq(id),any(Pageable.class))).thenReturn(Collections.nCopies(5001,new Attendance()));
        assertThatThrownBy(()->service.attendanceExport(id)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("5,000");
        var page=ArgumentCaptor.forClass(Pageable.class);
        verify(attendance).findBySessionIdOrderByPlayerId(eq(id),page.capture());
        assertThat(page.getValue().getPageSize()).isEqualTo(5001);
    }
    @Test void emptySummaryHasNoInventedAttendanceRate() {
        UUID team=UUID.randomUUID();
        when(sessions.countStatuses(team)).thenReturn(List.of());
        when(attendance.countStatusesByTeam(team)).thenReturn(List.of());
        var result=service.summary(team);
        assertThat(result.markedAttendanceCount()).isZero(); assertThat(result.scheduledSessions()).isZero();
        assertThat(result.attendanceRatePct()).isNull(); verify(directory).assertTeam(team);
    }
}
