package com.aistudyguide.services.classroom;

import com.aistudyguide.common.exception.ApiException;
import com.aistudyguide.dto.request.ScheduleRequest;
import com.aistudyguide.dto.response.ScheduleResponse;
import com.aistudyguide.entity.classroom.ClassSchedule;
import com.aistudyguide.entity.classroom.Classroom;
import com.aistudyguide.repo.classroom.ClassScheduleRepository;
import com.aistudyguide.repo.classroom.ClassroomRepository;
import com.aistudyguide.services.calendar.GoogleCalendarService;
import com.aistudyguide.services.calendar.ScheduleEvent;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * The weekly schedule of the teacher's classes. Every lookup goes through the class ownership check (404 for another
 * teacher's class). Not transactional on purpose: each save is its own short transaction and Google is called between
 * them, so a slow or failing Google never holds a database transaction open or loses the schedule.
 */
@Service
public class TeacherScheduleService {

    private static final Logger log = LoggerFactory.getLogger(TeacherScheduleService.class);
    /** shortcut: a plain cap per class, no paging; raise it if a class really meets more than this each week. */
    private static final int MAX_PER_CLASS = 30;
    private static final long MAX_SPAN_DAYS = 400;

    private final ClassroomRepository classes;
    private final ClassScheduleRepository schedules;
    private final GoogleCalendarService google;

    public TeacherScheduleService(ClassroomRepository classes, ClassScheduleRepository schedules,
                                  GoogleCalendarService google) {
        this.classes = classes;
        this.schedules = schedules;
        this.google = google;
    }

    public List<ScheduleResponse> list(UUID teacherId, UUID classId) {
        owned(teacherId, classId);
        return schedules.findByClassIdOrderByWeekdayAscStartTimeAsc(classId).stream().map(TeacherScheduleService::view).toList();
    }

    public ScheduleResponse create(UUID teacherId, UUID classId, ScheduleRequest request) {
        Classroom classroom = owned(teacherId, classId);
        validate(request);
        if (schedules.countByClassId(classId) >= MAX_PER_CLASS) {
            throw ApiException.badRequest("TOO_MANY_SESSIONS", "Mỗi lớp có tối đa " + MAX_PER_CLASS + " buổi học mỗi tuần.");
        }
        ClassSchedule schedule = new ClassSchedule(classId);
        fill(schedule, request);
        schedule = schedules.save(schedule);
        log.info("Class schedule created");
        return view(syncOne(teacherId, classroom, schedule));
    }

    /** The old event is removed and a new one made, so the calendar never keeps a half-edited series. */
    public ScheduleResponse update(UUID teacherId, UUID classId, UUID id, ScheduleRequest request) {
        Classroom classroom = owned(teacherId, classId);
        validate(request);
        ClassSchedule schedule = schedules.findByIdAndClassId(id, classId).orElseThrow(ApiException::notFound);
        String oldEvent = schedule.getGoogleEventId();
        fill(schedule, request);
        schedule.setGoogleEventId(null);
        schedule = schedules.save(schedule);
        if (oldEvent != null) google.open(teacherId).ifPresent(calendar -> calendar.remove(oldEvent));
        log.info("Class schedule updated");
        return view(syncOne(teacherId, classroom, schedule));
    }

    public void delete(UUID teacherId, UUID classId, UUID id) {
        owned(teacherId, classId);
        ClassSchedule schedule = schedules.findByIdAndClassId(id, classId).orElseThrow(ApiException::notFound);
        removeFromGoogle(teacherId, List.of(schedule));
        schedules.delete(schedule);
        log.info("Class schedule deleted");
    }

    /** Creates the missing events for every session of every class of the teacher. Returns how many are still unsynced. */
    public int syncAll(UUID teacherId) {
        List<ClassSchedule> pending = schedules.findUnsyncedOfTeacher(teacherId);
        var calendar = google.open(teacherId);
        if (calendar.isEmpty()) return pending.size();
        int failed = 0;
        for (ClassSchedule schedule : pending) {
            Classroom classroom = classes.findById(schedule.getClassId()).orElse(null);
            String eventId = classroom == null ? null : calendar.get().create(classroom.getName(), schedule);
            if (eventId == null) {
                failed++;
            } else {
                schedule.setGoogleEventId(eventId);
                schedules.save(schedule);
            }
        }
        log.info("Class schedules synced: total={} failed={}", pending.size(), failed);
        return failed;
    }

    /** Called before a class is deleted: the database cascade removes the rows, but not the events in Google. */
    public void removeEventsOfClass(UUID teacherId, UUID classId) {
        removeFromGoogle(teacherId, schedules.findByClassIdOrderByWeekdayAscStartTimeAsc(classId));
    }

    /**
     * After a rename: recreates the events of the synced sessions of this class only, with the new name. If Google cannot
     * be reached, the sessions become "not synced" (the next sync creates them); if the account is no longer linked, the
     * event ids are kept so a later relink creates no duplicates.
     */
    public void recreateEvents(UUID teacherId, Classroom classroom) {
        List<ClassSchedule> synced = schedules.findByClassIdOrderByWeekdayAscStartTimeAsc(classroom.getId()).stream()
                .filter(s -> s.getGoogleEventId() != null).toList();
        if (synced.isEmpty()) return;
        var calendar = google.open(teacherId);
        if (calendar.isEmpty()) {
            if (google.isLinked(teacherId)) {
                synced.forEach(s -> s.setGoogleEventId(null));
                schedules.saveAll(synced);
            }
            return;
        }
        int failed = 0;
        for (ClassSchedule schedule : synced) {
            String oldEvent = schedule.getGoogleEventId();
            schedule.setGoogleEventId(null);
            schedules.save(schedule);
            calendar.get().remove(oldEvent);
            String eventId = calendar.get().create(classroom.getName(), schedule);
            if (eventId == null) {
                failed++;
            } else {
                schedule.setGoogleEventId(eventId);
                schedules.save(schedule);
            }
        }
        log.info("Class events recreated: total={} failed={}", synced.size(), failed);
    }

    private void removeFromGoogle(UUID teacherId, List<ClassSchedule> rows) {
        List<String> events = rows.stream().map(ClassSchedule::getGoogleEventId).filter(id -> id != null).toList();
        if (events.isEmpty()) return;
        google.open(teacherId).ifPresent(calendar -> events.forEach(calendar::remove));
    }

    private ClassSchedule syncOne(UUID teacherId, Classroom classroom, ClassSchedule schedule) {
        var calendar = google.open(teacherId);
        if (calendar.isEmpty()) return schedule;
        String eventId = calendar.get().create(classroom.getName(), schedule);
        if (eventId == null) return schedule;
        schedule.setGoogleEventId(eventId);
        return schedules.save(schedule);
    }

    private static void fill(ClassSchedule schedule, ScheduleRequest request) {
        schedule.set(request.weekday(), request.startTime(), request.endTime(), request.startsOn(), request.endsOn(),
                blankToNull(request.room()), blankToNull(request.note()));
    }

    private static void validate(ScheduleRequest request) {
        if (!request.endTime().isAfter(request.startTime())) {
            throw ApiException.badRequest("INVALID_TIME_RANGE", "Giờ kết thúc phải sau giờ bắt đầu.");
        }
        if (request.endsOn().isBefore(request.startsOn())) {
            throw ApiException.badRequest("INVALID_DATE_RANGE", "Ngày kết thúc phải sau hoặc trùng ngày bắt đầu.");
        }
        if (ChronoUnit.DAYS.between(request.startsOn(), request.endsOn()) > MAX_SPAN_DAYS) {
            throw ApiException.badRequest("DATE_RANGE_TOO_LONG", "Khoảng ngày tối đa khoảng một năm.");
        }
        if (ScheduleEvent.firstDate(request.startsOn(), request.weekday()).isAfter(request.endsOn())) {
            throw ApiException.badRequest("NO_SESSION_IN_RANGE", "Khoảng ngày này không có buổi nào vào thứ đã chọn.");
        }
    }

    private Classroom owned(UUID teacherId, UUID classId) {
        return classes.findByIdAndTeacherId(classId, teacherId).orElseThrow(ApiException::notFound);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static ScheduleResponse view(ClassSchedule s) {
        return new ScheduleResponse(s.getId(), s.getWeekday(), s.getStartTime(), s.getEndTime(), s.getStartsOn(),
                s.getEndsOn(), s.getRoom(), s.getNote(), s.getGoogleEventId() != null);
    }
}
