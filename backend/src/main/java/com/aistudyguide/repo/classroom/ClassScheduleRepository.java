package com.aistudyguide.repo.classroom;

import com.aistudyguide.entity.classroom.ClassSchedule;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ClassScheduleRepository extends JpaRepository<ClassSchedule, UUID> {

    List<ClassSchedule> findByClassIdOrderByWeekdayAscStartTimeAsc(UUID classId);

    Optional<ClassSchedule> findByIdAndClassId(UUID id, UUID classId);

    long countByClassId(UUID classId);

    /** Callers pass the id of the signed-in teacher. */
    @Query("""
            select s from ClassSchedule s, Classroom c
            where c.id = s.classId and c.teacherId = :teacherId and s.googleEventId is null
            """)
    List<ClassSchedule> findUnsyncedOfTeacher(UUID teacherId);
}
