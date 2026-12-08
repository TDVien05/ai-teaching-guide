package com.aistudyguide.repo.classwork;

import com.aistudyguide.dto.response.ClassSubmissionResponse;
import com.aistudyguide.entity.classwork.ClassSubmission;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ClassSubmissionRepository extends JpaRepository<ClassSubmission, UUID> {

    Optional<ClassSubmission> findByAssignmentIdAndStudentId(UUID assignmentId, UUID studentId);

    @Modifying(clearAutomatically = true)
    @Query(value = """
            insert into class_submissions (assignment_id, student_id, content, submitted_at)
            values (:assignmentId, :studentId, :content, :submittedAt)
            on conflict (assignment_id, student_id)
            do update set content = excluded.content, submitted_at = excluded.submitted_at
            """, nativeQuery = true)
    void upsert(UUID assignmentId, UUID studentId, String content, Instant submittedAt);

    /**
     * Callers must have checked that the assignment is in a class of the teacher. A student who left or was removed is
     * not listed; their submission shows again if they rejoin.
     */
    @Query("""
            select new com.aistudyguide.dto.response.ClassSubmissionResponse(u.displayName, s.content, s.submittedAt)
            from ClassSubmission s, ClassAssignment a, ClassMember m, User u
            where s.assignmentId = :assignmentId and a.id = s.assignmentId and m.classId = a.classId
                and m.studentId = s.studentId and u.id = s.studentId
            order by s.submittedAt
            """)
    List<ClassSubmissionResponse> findForTeacher(UUID assignmentId);
}
