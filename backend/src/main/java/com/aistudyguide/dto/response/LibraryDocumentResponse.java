package com.aistudyguide.dto.response;

import com.aistudyguide.entity.library.GraphStep;
import com.aistudyguide.entity.library.LibraryDocument;
import com.aistudyguide.entity.library.UploadStep;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * A document and the progress of all its tasks: storing the file, then building the knowledge graph.
 *
 * @param status      PROCESSING, FAILED, STORED (stored, no graph yet) or READY (in the graph)
 * @param steps       every task in order; its size is the total
 * @param stepsDone   how many of them are finished
 * @param currentStep the running or failed task; null otherwise
 * @param pagesRead   pages the AI has read for the graph
 * @param canBuildGraph the graph can be started or retried
 */
public record LibraryDocumentResponse(UUID id, String title, Integer grade, String mediaType, long sizeBytes,
                                      Integer pageCount, String status, List<String> steps, int stepsDone,
                                      String currentStep, int pagesRead, boolean canBuildGraph, GraphSummary graph,
                                      String errorCode, String errorMessage, Instant createdAt) {

    /** @param dropped items or labels removed because the page text did not support them */
    public record GraphSummary(int lessons, int texts, int exercises, int dropped) {
    }

    private static final List<String> STEPS = Stream.concat(Stream.of(UploadStep.values()).map(Enum::name),
            Stream.of(GraphStep.values()).map(Enum::name)).toList();

    public static LibraryDocumentResponse from(LibraryDocument d) {
        String status;
        int done;
        Enum<?> current;
        String errorCode;
        String errorMessage;
        if (d.getStatus() != LibraryDocument.Status.READY) {
            status = d.getStatus().name();
            done = d.getStepsDone();
            current = d.getCurrentStep();
            errorCode = d.getErrorCode();
            errorMessage = d.getErrorMessage();
        } else {
            LibraryDocument.GraphStatus graph = d.getGraphStatus();
            status = switch (graph) {
                case NOT_STARTED -> "STORED";
                case QUEUED, PROCESSING -> "PROCESSING";
                case READY -> "READY";
                case FAILED -> "FAILED";
            };
            // A finished graph stays complete even if tasks are added later.
            done = graph == LibraryDocument.GraphStatus.READY ? STEPS.size()
                    : UploadStep.values().length + d.getGraphStepsDone();
            current = graph == LibraryDocument.GraphStatus.READY ? null : d.getGraphStep();
            errorCode = d.getGraphErrorCode();
            errorMessage = d.getGraphErrorMessage();
        }
        GraphSummary summary = d.getGraphStatus() != LibraryDocument.GraphStatus.READY ? null : new GraphSummary(
                d.getGraphLessonCount(), d.getGraphTextCount(), d.getGraphExerciseCount(), d.getGraphDroppedCount());
        return new LibraryDocumentResponse(d.getId(), d.getTitle(), d.getGrade(), d.getMediaType(), d.getSizeBytes(),
                d.getPageCount(), status, STEPS, done, current == null ? null : current.name(), d.getGraphPagesDone(),
                d.canBuildGraph(), summary, errorCode, errorMessage, d.getCreatedAt());
    }
}
