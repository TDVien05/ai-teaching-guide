package com.aistudyguide.repo.classroom;

import com.aistudyguide.dto.response.ClassMemberResponse;
import com.aistudyguide.dto.response.JoinedClassResponse;
import com.aistudyguide.entity.classroom.ClassMember;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ClassMemberRepository extends JpaRepository<ClassMember, UUID> {

    /** Returns 0 when the student is already a member, including when two requests race. */
    @Modifying
    @Query(value = """
            insert into class_members (class_id, student_id) values (:classId, :studentId)
            on conflict (class_id, student_id) do nothing
            """, nativeQuery = true)
    int add(UUID classId, UUID studentId);

    long deleteByIdAndClassId(UUID id, UUID classId);

    long deleteByClassIdAndStudentId(UUID classId, UUID studentId);

    /** Callers must have checked that the class belongs to the teacher. Only the fields of the record are exposed. */
    @Query("""
            select new com.aistudyguide.dto.response.ClassMemberResponse(m.id, u.displayName, m.joinedAt)
            from ClassMember m, User u
            where u.id = m.studentId and m.classId = :classId order by m.joinedAt
            """)
    List<ClassMemberResponse> findMembers(UUID classId);

    @Query("""
            select new com.aistudyguide.dto.response.JoinedClassResponse(c.id, c.name, u.displayName, m.joinedAt)
            from ClassMember m, Classroom c, User u
            where c.id = m.classId and u.id = c.teacherId and m.studentId = :studentId order by m.joinedAt desc
            """)
    List<JoinedClassResponse> findJoined(UUID studentId);
}
