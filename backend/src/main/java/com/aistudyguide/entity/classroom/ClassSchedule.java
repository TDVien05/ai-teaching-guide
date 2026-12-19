package com.aistudyguide.entity.classroom;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One weekly session of a class. Times are wall-clock times in the app's timezone. They are bound as LOCAL_TIME because
 * hibernate.jdbc.time_zone would otherwise shift them by the offset of the JVM's timezone.
 */
@Entity
@Table(name = "class_schedules")
public class ClassSchedule {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "class_id", nullable = false, updatable = false)
    private UUID classId;

    /** ISO day of week: 1 = Monday ... 7 = Sunday. */
    @Column(nullable = false)
    private short weekday;

    @JdbcTypeCode(SqlTypes.LOCAL_TIME)
    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @JdbcTypeCode(SqlTypes.LOCAL_TIME)
    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Column(name = "starts_on", nullable = false)
    private LocalDate startsOn;

    @Column(name = "ends_on", nullable = false)
    private LocalDate endsOn;

    @Column(length = 100)
    private String room;

    @Column(length = 500)
    private String note;

    @Column(name = "google_event_id", length = 100)
    private String googleEventId;

    protected ClassSchedule() {
    }

    public ClassSchedule(UUID classId) {
        this.classId = classId;
    }

    public void set(int weekday, LocalTime startTime, LocalTime endTime, LocalDate startsOn, LocalDate endsOn,
                    String room, String note) {
        this.weekday = (short) weekday;
        this.startTime = startTime;
        this.endTime = endTime;
        this.startsOn = startsOn;
        this.endsOn = endsOn;
        this.room = room;
        this.note = note;
    }

    public UUID getId() { return id; }
    public UUID getClassId() { return classId; }
    public int getWeekday() { return weekday; }
    public LocalTime getStartTime() { return startTime; }
    public LocalTime getEndTime() { return endTime; }
    public LocalDate getStartsOn() { return startsOn; }
    public LocalDate getEndsOn() { return endsOn; }
    public String getRoom() { return room; }
    public String getNote() { return note; }
    public String getGoogleEventId() { return googleEventId; }
    public void setGoogleEventId(String googleEventId) { this.googleEventId = googleEventId; }
}
