package com.aistudyguide.repo.attachment;

import com.aistudyguide.entity.attachment.AttachmentPage;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface AttachmentPageRepository extends JpaRepository<AttachmentPage, UUID> {

    List<AttachmentPage> findByAttachmentIdOrderByPageNumber(UUID attachmentId);

    @Modifying
    @Query("delete from AttachmentPage p where p.attachmentId = :attachmentId")
    void deleteByAttachmentId(UUID attachmentId);
}
