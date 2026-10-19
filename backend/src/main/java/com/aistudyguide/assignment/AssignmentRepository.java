package com.aistudyguide.assignment;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface AssignmentRepository extends JpaRepository<Assignment, UUID> {

    /** Mọi truy cập theo id đều đi kèm userId để chống IDOR; không tồn tại hay không sở hữu đều là 404. */
    Optional<Assignment> findByIdAndUserId(UUID id, UUID userId);

    /** Khoá dòng khi nhiều worker trích xuất cùng cập nhật bản nháp của một bài. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Assignment a where a.id = :id")
    Optional<Assignment> findByIdForUpdate(UUID id);

    Optional<Assignment> findByUserIdAndIdempotencyKey(UUID userId, String idempotencyKey);

    Page<Assignment> findByUserIdOrderByUpdatedAtDesc(UUID userId, Pageable pageable);

    Page<Assignment> findByUserIdAndSubjectOrderByUpdatedAtDesc(UUID userId, String subject, Pageable pageable);

    interface ProgressCounts {
        UUID getAssignmentId();
        long getTotalSteps();
        long getCompletedSteps();
        long getHintsRequested();
    }

    @Query(nativeQuery = true, value = """
            select a.id as "assignmentId",
                   count(s.id) as "totalSteps",
                   count(p.id) filter (where p.status = 'COMPLETED_BY_STUDENT') as "completedSteps",
                   coalesce(sum(p.hints_requested), 0) as "hintsRequested"
            from assignments a
            join roadmaps r on r.assignment_id = a.id and r.status = 'ACTIVE'
            join roadmap_steps s on s.roadmap_id = r.id
            left join step_progress p on p.step_id = s.id and p.user_id = a.user_id
            where a.user_id = :userId and a.id in (:ids)
            group by a.id
            """)
    List<ProgressCounts> progressCounts(UUID userId, Collection<UUID> ids);
}
