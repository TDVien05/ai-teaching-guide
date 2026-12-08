package com.aistudyguide.repo.classroom;

import com.aistudyguide.dto.response.TeacherClassResponse;
import com.aistudyguide.entity.classroom.Classroom;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ClassroomRepository extends JpaRepository<Classroom, UUID> {

    Optional<Classroom> findByIdAndTeacherId(UUID id, UUID teacherId);

    Optional<Classroom> findByJoinCode(String joinCode);

    boolean existsByJoinCode(String joinCode);

    @Query("""
            select new com.aistudyguide.dto.response.TeacherClassResponse(c.id, c.name, c.joinCode,
                (select count(m) from ClassMember m where m.classId = c.id), c.createdAt)
            from Classroom c where c.teacherId = :teacherId order by c.createdAt desc
            """)
    List<TeacherClassResponse> findByTeacher(UUID teacherId);
}
