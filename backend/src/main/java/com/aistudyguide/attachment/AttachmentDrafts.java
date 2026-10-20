package com.aistudyguide.attachment;

import com.aistudyguide.assignment.Assignment;
import com.aistudyguide.assignment.AssignmentRepository;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cập nhật bản nháp đề bài từ các tệp đã đọc xong (theo thứ tự tải lên). Chỉ áp dụng khi bài còn DRAFT:
 * đề học sinh đã xác nhận không bao giờ bị ghi đè.
 */
@Component
public class AttachmentDrafts {

    private final AssignmentRepository assignments;
    private final AttachmentRepository attachments;

    public AttachmentDrafts(AssignmentRepository assignments, AttachmentRepository attachments) {
        this.assignments = assignments;
        this.attachments = attachments;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recompute(UUID assignmentId) {
        Assignment assignment = assignments.findByIdForUpdate(assignmentId).orElse(null);
        if (assignment == null || assignment.getStatus() != Assignment.Status.DRAFT) {
            return;
        }
        String draft = attachments.findByAssignmentIdOrderByCreatedAtAsc(assignmentId).stream()
                .filter(a -> a.getExtractionStatus() == Attachment.ExtractionStatus.DONE)
                .map(Attachment::getExtractedText)
                .filter(t -> t != null && !t.isBlank())
                .collect(Collectors.joining("\n\n"));
        assignment.setDraftPromptText(draft.isBlank() ? null : draft);
        assignments.saveAndFlush(assignment);
    }
}
