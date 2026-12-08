package com.aistudyguide.services.classroom;

import com.aistudyguide.common.exception.ApiException;
import com.aistudyguide.dto.request.JoinClassRequest;
import com.aistudyguide.dto.response.JoinedClassResponse;
import com.aistudyguide.entity.classroom.Classroom;
import com.aistudyguide.repo.classroom.ClassMemberRepository;
import com.aistudyguide.repo.classroom.ClassroomRepository;
import com.aistudyguide.services.auth.LoginAttemptLimiter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Joining classes and listing the signed-in student's classes. */
@Service
public class StudentClassService {

    private static final Logger log = LoggerFactory.getLogger(StudentClassService.class);

    private final ClassroomRepository classes;
    private final ClassMemberRepository members;
    private final PasswordEncoder passwordEncoder;
    /**
     * Failed joins per student, separate from the login counters. A success does not reset it: otherwise a student
     * could keep guessing by joining a class they already know between attempts.
     */
    private final LoginAttemptLimiter failedJoins = new LoginAttemptLimiter();
    /** Checked when the code is unknown, so both failures take about as long. */
    private final String unknownCodeHash;

    public StudentClassService(ClassroomRepository classes, ClassMemberRepository members,
                               PasswordEncoder passwordEncoder) {
        this.classes = classes;
        this.members = members;
        this.passwordEncoder = passwordEncoder;
        this.unknownCodeHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /** Joining a class the student is already in succeeds and changes nothing. */
    @Transactional
    public JoinedClassResponse join(UUID studentId, JoinClassRequest request) {
        String attemptKey = studentId.toString();
        if (failedJoins.isBlocked(attemptKey)) {
            log.warn("Class join refused: code=TOO_MANY_JOIN_ATTEMPTS");
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_JOIN_ATTEMPTS",
                    "Em đã nhập sai nhiều lần. Hãy đợi khoảng 15 phút rồi thử lại nhé.");
        }
        Optional<Classroom> found = classes.findByJoinCode(request.code().replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT));
        boolean matches = passwordEncoder.matches(request.password(),
                found.map(Classroom::getJoinPasswordHash).orElse(unknownCodeHash));
        if (found.isEmpty() || !matches) {
            failedJoins.recordFailure(attemptKey);
            log.info("Class join refused: code=CLASS_JOIN_FAILED");
            // One answer for both cases, so class codes cannot be probed.
            throw ApiException.badRequest("CLASS_JOIN_FAILED",
                    "Mã lớp hoặc mật khẩu chưa đúng. Em kiểm tra lại nhé.");
        }
        UUID classId = found.get().getId();
        if (members.add(classId, studentId) > 0) {
            log.info("Class joined");
        }
        return members.findJoined(studentId).stream()
                .filter(joined -> joined.id().equals(classId))
                .findFirst()
                .orElseThrow(ApiException::notFound);
    }

    @Transactional
    public void leave(UUID studentId, UUID classId) {
        if (members.deleteByClassIdAndStudentId(classId, studentId) == 0) {
            throw ApiException.notFound();
        }
        log.info("Class left");
    }

    @Transactional(readOnly = true)
    public List<JoinedClassResponse> list(UUID studentId) {
        return members.findJoined(studentId);
    }
}
