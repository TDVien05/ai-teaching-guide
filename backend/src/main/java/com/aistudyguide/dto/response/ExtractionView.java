package com.aistudyguide.dto.response;

import com.aistudyguide.entity.assignment.Assignment;
import java.util.List;
import java.util.UUID;

/**
 * Assignment confirmation screen: {@code text} is the draft assembled from the files read so far (or the typed
 * assignment); {@code processing} = some files are still being read (the client should poll again in a few seconds).
 */
public record ExtractionView(UUID assignmentId, Assignment.InputType inputType, String text,
                             List<String> warnings, boolean requiresConfirmation, boolean processing,
                             List<AttachmentView> attachments) {
}
