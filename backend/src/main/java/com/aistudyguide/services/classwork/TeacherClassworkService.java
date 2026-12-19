package com.aistudyguide.services.classwork;

import com.aistudyguide.common.exception.ApiException;
import com.aistudyguide.dto.request.CreateClassworkRequest;
import com.aistudyguide.dto.response.ClassSubmissionResponse;
import com.aistudyguide.dto.response.SubmissionStatusResponse;
import com.aistudyguide.dto.response.TeacherClassworkResponse;
import com.aistudyguide.entity.classwork.ClassAssignment;
import com.aistudyguide.repo.classroom.ClassroomRepository;
import com.aistudyguide.repo.classwork.ClassAssignmentRepository;
import com.aistudyguide.repo.classwork.ClassSubmissionRepository;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Work of the signed-in teacher's classes. Every call checks that the class belongs to the teacher. */
@Service
public class TeacherClassworkService {

    private static final Logger log = LoggerFactory.getLogger(TeacherClassworkService.class);

    private final ClassroomRepository classes;
    private final ClassAssignmentRepository assignments;
    private final ClassSubmissionRepository submissions;

    public TeacherClassworkService(ClassroomRepository classes, ClassAssignmentRepository assignments,
                                   ClassSubmissionRepository submissions) {
        this.classes = classes;
        this.assignments = assignments;
        this.submissions = submissions;
    }

    @Transactional
    public TeacherClassworkResponse create(UUID teacherId, UUID classId, CreateClassworkRequest request) {
        requireOwnClass(teacherId, classId);
        if (request.dueAt() != null && !request.dueAt().isAfter(Instant.now())) {
            throw ApiException.badRequest("DUE_IN_PAST", "Hạn nộp phải ở sau thời điểm hiện tại.");
        }
        ClassAssignment saved = assignments.save(new ClassAssignment(classId, request.title().trim(),
                request.content().strip(), request.dueAt()));
        log.info("Classwork created: hasDeadline={}", saved.getDueAt() != null);
        return new TeacherClassworkResponse(saved.getId(), saved.getTitle(), saved.getContent(), saved.getDueAt(),
                saved.getCreatedAt(), 0);
    }

    @Transactional(readOnly = true)
    public List<TeacherClassworkResponse> list(UUID teacherId, UUID classId) {
        requireOwnClass(teacherId, classId);
        return assignments.findByClass(classId);
    }

    @Transactional(readOnly = true)
    public List<ClassSubmissionResponse> submissions(UUID teacherId, UUID classId, UUID assignmentId) {
        return submissions.findForTeacher(owned(teacherId, classId, assignmentId).getId());
    }

    @Transactional(readOnly = true)
    public List<SubmissionStatusResponse> status(UUID teacherId, UUID classId, UUID assignmentId) {
        return submissions.findStatus(classId, owned(teacherId, classId, assignmentId).getId());
    }

    /** Full replacement. An unchanged deadline is accepted even if it has passed; a changed one must be in the future. */
    @Transactional
    public void update(UUID teacherId, UUID classId, UUID assignmentId, CreateClassworkRequest request) {
        ClassAssignment work = owned(teacherId, classId, assignmentId);
        boolean deadlineChanged = !Objects.equals(request.dueAt(), work.getDueAt());
        if (deadlineChanged && request.dueAt() != null && !request.dueAt().isAfter(Instant.now())) {
            throw ApiException.badRequest("DUE_IN_PAST", "Hạn nộp phải ở sau thời điểm hiện tại.");
        }
        work.update(request.title().trim(), request.content().strip(), request.dueAt());
        log.info("Classwork updated: hasDeadline={}, deadlineChanged={}", request.dueAt() != null, deadlineChanged);
    }

    /** Submissions go with it (database cascade). */
    @Transactional
    public void delete(UUID teacherId, UUID classId, UUID assignmentId) {
        assignments.delete(owned(teacherId, classId, assignmentId));
        log.info("Classwork deleted");
    }

    private ClassAssignment owned(UUID teacherId, UUID classId, UUID assignmentId) {
        requireOwnClass(teacherId, classId);
        return assignments.findByIdAndClassId(assignmentId, classId).orElseThrow(ApiException::notFound);
    }

    private void requireOwnClass(UUID teacherId, UUID classId) {
        classes.findByIdAndTeacherId(classId, teacherId).orElseThrow(ApiException::notFound);
    }
}
