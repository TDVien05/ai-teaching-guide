package com.aistudyguide.dto.response;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/** {@code synced}: the session exists as an event in the teacher's Google Calendar. */
public record ScheduleResponse(UUID id, int weekday, LocalTime startTime, LocalTime endTime, LocalDate startsOn,
                               LocalDate endsOn, String room, String note, boolean synced) {
}
