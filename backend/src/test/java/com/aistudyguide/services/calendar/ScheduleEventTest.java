package com.aistudyguide.services.calendar;

import static org.assertj.core.api.Assertions.assertThat;

import com.aistudyguide.entity.classroom.ClassSchedule;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ScheduleEventTest {

    @SuppressWarnings("unchecked")
    @Test
    void startsOnTheFirstMatchingWeekdayAndEndsAtTheLastDay() {
        ClassSchedule schedule = new ClassSchedule(UUID.randomUUID());
        // 2026-01-07 is a Wednesday; the session is on Mondays, so the first one is 2026-01-12.
        schedule.set(1, LocalTime.of(7, 30), LocalTime.of(9, 0), LocalDate.of(2026, 1, 7), LocalDate.of(2026, 5, 31),
                "Phòng 201", "Mang theo sách");

        Map<String, Object> event = ScheduleEvent.body("Ngữ văn 7A", schedule);

        assertThat(((Map<String, String>) event.get("start")).get("dateTime")).isEqualTo("2026-01-12T07:30:00");
        assertThat(((Map<String, String>) event.get("end")).get("dateTime")).isEqualTo("2026-01-12T09:00:00");
        assertThat(((Map<String, String>) event.get("start")).get("timeZone")).isEqualTo("Asia/Ho_Chi_Minh");
        // 23:59:59 on 31 May in Vietnam (UTC+7) is 16:59:59 UTC the same day.
        assertThat((List<String>) event.get("recurrence")).containsExactly("RRULE:FREQ=WEEKLY;BYDAY=MO;UNTIL=20260531T165959Z");
        assertThat(event.get("summary")).isEqualTo("Ngữ văn 7A");
        assertThat(event.get("location")).isEqualTo("Phòng 201");
        assertThat(event.get("description")).isEqualTo("Mang theo sách");
    }

    @Test
    void leavesOutEmptyRoomAndNote() {
        ClassSchedule schedule = new ClassSchedule(UUID.randomUUID());
        schedule.set(7, LocalTime.of(8, 0), LocalTime.of(9, 0), LocalDate.of(2026, 1, 4), LocalDate.of(2026, 2, 1), null, null);

        Map<String, Object> event = ScheduleEvent.body("Ngữ văn 8B", schedule);

        assertThat(event).doesNotContainKeys("location", "description");
        assertThat(ScheduleEvent.firstDate(LocalDate.of(2026, 1, 4), 7)).isEqualTo(LocalDate.of(2026, 1, 4));
    }
}
