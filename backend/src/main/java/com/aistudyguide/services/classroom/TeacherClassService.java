package com.aistudyguide.services.classroom;

import com.aistudyguide.common.exception.ApiException;
import com.aistudyguide.dto.request.CreateClassRequest;
import com.aistudyguide.dto.response.ClassMemberResponse;
import com.aistudyguide.dto.response.TeacherClassResponse;
import com.aistudyguide.entity.classroom.Classroom;
import com.aistudyguide.repo.classroom.ClassMemberRepository;
import com.aistudyguide.repo.classroom.ClassroomRepository;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Classes of the signed-in teacher. Every lookup is scoped by teacherId. */
@Service
public class TeacherClassService {

    private static final Logger log = LoggerFactory.getLogger(TeacherClassService.class);

    /** No 0/O or 1/I, so a code read from a board cannot be mistyped that way. */
    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 8;

    private final ClassroomRepository classes;
    private final ClassMemberRepository members;
    private final TeacherScheduleService schedules;
    private final PasswordEncoder passwordEncoder;
    private final SecureRandom random = new SecureRandom();

    public TeacherClassService(ClassroomRepository classes, ClassMemberRepository members,
                               TeacherScheduleService schedules, PasswordEncoder passwordEncoder) {
        this.classes = classes;
        this.members = members;
        this.schedules = schedules;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public TeacherClassResponse create(UUID teacherId, CreateClassRequest request) {
        Classroom classroom = classes.save(new Classroom(teacherId, request.name().trim(), newCode(),
                hash(request.joinPassword())));
        log.info("Class created");
        return new TeacherClassResponse(classroom.getId(), classroom.getName(), classroom.getJoinCode(), 0,
                classroom.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public List<TeacherClassResponse> list(UUID teacherId) {
        return classes.findByTeacher(teacherId);
    }

    @Transactional(readOnly = true)
    public List<ClassMemberResponse> members(UUID teacherId, UUID classId) {
        return members.findMembers(owned(teacherId, classId).getId());
    }

    /**
     * Not transactional (like delete): the name is saved first, then the events already in Google are recreated with it.
     * A Google failure never undoes the rename.
     */
    public void rename(UUID teacherId, UUID classId, String name) {
        Classroom classroom = owned(teacherId, classId);
        String trimmed = name.trim();
        if (trimmed.equals(classroom.getName())) return;
        classroom.rename(trimmed);
        classes.save(classroom);
        log.info("Class renamed");
        schedules.recreateEvents(teacherId, classroom);
    }

    /** Members stay in the class; only later joins need the new password. */
    @Transactional
    public void changePassword(UUID teacherId, UUID classId, String joinPassword) {
        owned(teacherId, classId).changeJoinPasswordHash(hash(joinPassword));
        log.info("Class password changed");
    }

    /** The removed student can join again with the code and password. */
    @Transactional
    public void removeMember(UUID teacherId, UUID classId, UUID memberId) {
        if (members.deleteByIdAndClassId(memberId, owned(teacherId, classId).getId()) == 0) {
            throw ApiException.notFound();
        }
        log.info("Class member removed");
    }

    /**
     * Memberships and schedule rows go with the class (database cascade). The Google events do not, so they are removed
     * first, outside the transaction.
     */
    public void delete(UUID teacherId, UUID classId) {
        Classroom classroom = owned(teacherId, classId);
        schedules.removeEventsOfClass(teacherId, classId);
        classes.delete(classroom);
        log.info("Class deleted");
    }

    private Classroom owned(UUID teacherId, UUID classId) {
        return classes.findByIdAndTeacherId(classId, teacherId).orElseThrow(ApiException::notFound);
    }

    private String hash(String joinPassword) {
        if (joinPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw ApiException.badRequest("PASSWORD_TOO_LONG", "Mật khẩu lớp quá dài.");
        }
        return passwordEncoder.encode(joinPassword);
    }

    /** The unique constraint on join_code still protects against the (very unlikely) race. */
    private String newCode() {
        String code;
        do {
            StringBuilder builder = new StringBuilder(CODE_LENGTH);
            for (int i = 0; i < CODE_LENGTH; i++) {
                builder.append(CODE_ALPHABET.charAt(random.nextInt(CODE_ALPHABET.length())));
            }
            code = builder.toString();
        } while (classes.existsByJoinCode(code));
        return code;
    }
}
