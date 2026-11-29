package com.aistudyguide.repo.attachment;

import com.aistudyguide.entity.attachment.Attachment;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface AttachmentRepository extends JpaRepository<Attachment, UUID> {

    List<Attachment> findByAssignmentIdOrderByCreatedAtAsc(UUID assignmentId);

    long countByAssignmentId(UUID assignmentId);

    Optional<Attachment> findByIdAndAssignmentId(UUID id, UUID assignmentId);

    /** Claims work atomically: only one worker can move PENDING -> PROCESSING. */
    @Modifying
    @Query(nativeQuery = true, value = """
            update attachments set extraction_status = 'PROCESSING', updated_at = now()
            where id = :id and extraction_status = 'PENDING'""")
    int claimForProcessing(UUID id);

    @Query("select a.id from Attachment a where a.extractionStatus = 'PENDING' order by a.createdAt")
    List<UUID> findPendingIds();

    /** A worker died mid-way (container restart) -> return the file to the queue. */
    @Modifying
    @Query(nativeQuery = true, value = """
            update attachments set extraction_status = 'PENDING', updated_at = now()
            where extraction_status = 'PROCESSING' and updated_at < :before""")
    int requeueStale(Instant before);

    @Query("select a from Attachment a where a.fileDeletedAt is null and a.expiresAt < :now")
    List<Attachment> findExpiredWithFile(Instant now);

    @Query("select a.storageKey from Attachment a where a.storageKey in :keys")
    List<String> findExistingKeys(Collection<String> keys);

    @Query("select a.storageKey from Attachment a where a.assignmentId = :assignmentId and a.fileDeletedAt is null")
    List<String> findLiveKeysByAssignment(UUID assignmentId);

    @Query(nativeQuery = true, value = """
            select t.storage_key from attachments t join assignments a on a.id = t.assignment_id
            where a.user_id = :userId and t.file_deleted_at is null""")
    List<String> findLiveKeysByUser(UUID userId);
}
