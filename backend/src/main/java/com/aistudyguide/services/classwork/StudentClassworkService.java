package com.aistudyguide.services.classwork;

import com.aistudyguide.common.exception.ApiException;
import com.aistudyguide.dto.response.StudentClassworkItem;
import com.aistudyguide.dto.response.StudentClassworkResponse;
import com.aistudyguide.entity.classwork.ClassAssignment;
import com.aistudyguide.entity.classwork.ClassSubmission;
import com.aistudyguide.repo.classroom.ClassroomRepository;
import com.aistudyguide.repo.classwork.ClassAssignmentRepository;
import com.aistudyguide.repo.classwork.ClassSubmissionRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Work of the classes the signed-in student is currently in. No AI reads or scores a submission. */
@Service
public class StudentClassworkService {

    private static final Logger log = LoggerFactory.getLogger(StudentClassworkService.class);

    private final ClassroomRepository classes;
    private final ClassAssignmentRepository assignments;
    private final ClassSubmissionRepository submissions;

    public StudentClassworkService(ClassroomRepository classes, ClassAssignmentRepository assignments,
                                   ClassSubmissionRepository submissions) {
        this.classes = classes;
        this.assignments = assignments;
        this.submissions = submissions;
    }

    @Transactional(readOnly = true)
    public List<StudentClassworkItem> list(UUID studentId) {
        return assignments.findForStudent(studentId);
    }

    @Transactional(readOnly = true)
    public StudentClassworkResponse get(UUID studentId, UUID assignmentId) {
        return view(studentId, member(studentId, assignmentId));
    }

    /** Submitting again replaces the earlier text, until the deadline (server time). */
    @Transactional
    public StudentClassworkResponse submit(UUID studentId, UUID assignmentId, String content) {
        ClassAssignment assignment = member(studentId, assignmentId);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        if (assignment.closedAt(now)) {
            log.info("Classwork submission refused: code=SUBMISSION_CLOSED");
            throw ApiException.conflict("SUBMISSION_CLOSED", "Đã hết hạn nộp bài nên em không nộp được nữa.");
        }
        submissions.upsert(assignmentId, studentId, content.strip(), now);
        log.info("Classwork submitted");
        return view(studentId, assignment);
    }

    private ClassAssignment member(UUID studentId, UUID assignmentId) {
        return assignments.findForMember(assignmentId, studentId).orElseThrow(ApiException::notFound);
    }

    private StudentClassworkResponse view(UUID studentId, ClassAssignment assignment) {
        ClassSubmission mine = submissions.findByAssignmentIdAndStudentId(assignment.getId(), studentId).orElse(null);
        String className = classes.findById(assignment.getClassId()).orElseThrow(ApiException::notFound).getName();
        return new StudentClassworkResponse(assignment.getId(), assignment.getTitle(), className,
                assignment.getContent(), assignment.getDueAt(),
                mine == null ? null : mine.getContent(), mine == null ? null : mine.getSubmittedAt());
    }
}
