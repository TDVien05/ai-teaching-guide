package com.aistudyguide.services.attachment;

import com.aistudyguide.entity.assignment.Assignment;
import com.aistudyguide.entity.attachment.Attachment;
import com.aistudyguide.repo.assignment.AssignmentRepository;
import com.aistudyguide.repo.attachment.AttachmentRepository;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Updates the assignment's draft prompt from files that finished reading (in upload order). Only applies while the
 * assignment is DRAFT: a prompt the student has confirmed is never overwritten.
 */
@Component
public class AttachmentDrafts {

    private static final Logger log = LoggerFactory.getLogger(AttachmentDrafts.class);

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
        log.debug("Recomputing draft prompt");
        String draft = attachments.findByAssignmentIdOrderByCreatedAtAsc(assignmentId).stream()
                .filter(a -> a.getExtractionStatus() == Attachment.ExtractionStatus.DONE)
                .map(Attachment::getExtractedText)
                .filter(t -> t != null && !t.isBlank())
                .collect(Collectors.joining("\n\n"));
        assignment.setDraftPromptText(draft.isBlank() ? null : draft);
        assignments.saveAndFlush(assignment);
    }
}
