package com.aistudyguide.services.calendar;

import com.aistudyguide.entity.classroom.ClassSchedule;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns a schedule row into the body of a recurring Google Calendar event. Only the class name, room and note are
 * sent: never the join code, the class password or anything about students.
 */
public final class ScheduleEvent {

    /** shortcut: one timezone for the whole app (Vietnam); make it a class setting if schools elsewhere use this. */
    public static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private static final String[] DAYS = {"MO", "TU", "WE", "TH", "FR", "SA", "SU"};
    /** Google wants RFC 3339 with seconds; LocalDateTime.toString() drops them when they are zero ("07:30"). */
    private static final DateTimeFormatter LOCAL = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static final DateTimeFormatter UNTIL = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");

    private ScheduleEvent() {
    }

    /** The first date on or after {@code startsOn} that falls on the session's weekday. */
    public static LocalDate firstDate(LocalDate startsOn, int weekday) {
        return startsOn.with(TemporalAdjusters.nextOrSame(DayOfWeek.of(weekday)));
    }

    public static Map<String, Object> body(String className, ClassSchedule schedule) {
        // DTSTART must itself match BYDAY, otherwise the calendar shows an extra session on the start date.
        LocalDate first = firstDate(schedule.getStartsOn(), schedule.getWeekday());
        String until = LocalDateTime.of(schedule.getEndsOn(), java.time.LocalTime.of(23, 59, 59))
                .atZone(ZONE).withZoneSameInstant(ZoneOffset.UTC).format(UNTIL);

        Map<String, Object> event = new LinkedHashMap<>();
        event.put("summary", className);
        if (schedule.getRoom() != null && !schedule.getRoom().isBlank()) event.put("location", schedule.getRoom());
        if (schedule.getNote() != null && !schedule.getNote().isBlank()) event.put("description", schedule.getNote());
        event.put("start", Map.of("dateTime", LocalDateTime.of(first, schedule.getStartTime()).format(LOCAL), "timeZone", ZONE.getId()));
        event.put("end", Map.of("dateTime", LocalDateTime.of(first, schedule.getEndTime()).format(LOCAL), "timeZone", ZONE.getId()));
        event.put("recurrence", List.of("RRULE:FREQ=WEEKLY;BYDAY=" + DAYS[schedule.getWeekday() - 1] + ";UNTIL=" + until));
        return event;
    }
}
