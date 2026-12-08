package com.aistudyguide.repo.classwork;

import com.aistudyguide.dto.response.StudentClassworkItem;
import com.aistudyguide.dto.response.TeacherClassworkResponse;
import com.aistudyguide.entity.classwork.ClassAssignment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ClassAssignmentRepository extends JpaRepository<ClassAssignment, UUID> {

    Optional<ClassAssignment> findByIdAndClassId(UUID id, UUID classId);

    /** Only for a current member of the class the work belongs to. */
    @Query("""
            select a from ClassAssignment a, ClassMember m
            where a.id = :id and m.classId = a.classId and m.studentId = :studentId
            """)
    Optional<ClassAssignment> findForMember(UUID id, UUID studentId);

    /** Callers must have checked that the class belongs to the teacher. Counts current members only. */
    @Query("""
            select new com.aistudyguide.dto.response.TeacherClassworkResponse(a.id, a.title, a.content, a.dueAt,
                a.createdAt, (select count(s) from ClassSubmission s, ClassMember m
                              where s.assignmentId = a.id and m.classId = a.classId and m.studentId = s.studentId))
            from ClassAssignment a where a.classId = :classId order by a.createdAt desc
            """)
    List<TeacherClassworkResponse> findByClass(UUID classId);

    @Query("""
            select new com.aistudyguide.dto.response.StudentClassworkItem(a.id, a.title, c.name, a.dueAt, a.createdAt,
                (select s.submittedAt from ClassSubmission s
                 where s.assignmentId = a.id and s.studentId = :studentId))
            from ClassAssignment a, Classroom c, ClassMember m
            where c.id = a.classId and m.classId = c.id and m.studentId = :studentId order by a.createdAt desc
            """)
    List<StudentClassworkItem> findForStudent(UUID studentId);
}
