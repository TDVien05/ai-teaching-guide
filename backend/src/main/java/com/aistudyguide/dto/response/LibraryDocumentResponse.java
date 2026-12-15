package com.aistudyguide.dto.response;

import com.aistudyguide.entity.library.LibraryDocument;
import com.aistudyguide.entity.library.UploadStep;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * A document and the progress of its upload tasks.
 *
 * @param status      PROCESSING, READY (stored) or FAILED
 * @param steps       every task in order; its size is the total
 * @param stepsDone   how many of them are finished
 * @param currentStep the running or failed task; null otherwise
 */
public record LibraryDocumentResponse(UUID id, String title, Integer grade, String mediaType, long sizeBytes,
                                      Integer pageCount, String status, List<String> steps, int stepsDone,
                                      String currentStep, String errorCode, String errorMessage, Instant createdAt) {

    private static final List<String> STEPS = Stream.of(UploadStep.values()).map(Enum::name).toList();

    public static LibraryDocumentResponse from(LibraryDocument d) {
        return new LibraryDocumentResponse(d.getId(), d.getTitle(), d.getGrade(), d.getMediaType(), d.getSizeBytes(),
                d.getPageCount(), d.getStatus().name(), STEPS, d.getStepsDone(),
                d.getCurrentStep() == null ? null : d.getCurrentStep().name(), d.getErrorCode(), d.getErrorMessage(),
                d.getCreatedAt());
    }
}
