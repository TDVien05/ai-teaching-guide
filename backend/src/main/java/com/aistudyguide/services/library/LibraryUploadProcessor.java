package com.aistudyguide.services.library;

import com.aistudyguide.common.exception.ApiException;
import com.aistudyguide.entity.library.LibraryDocument;
import com.aistudyguide.entity.library.UploadStep;
import com.aistudyguide.repo.library.LibraryDocumentRepository;
import com.aistudyguide.services.attachment.FileIntake;
import com.aistudyguide.services.attachment.FileTypeSniffer;
import com.aistudyguide.services.knowledge.KnowledgeIngestService;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Processes an admin document in the background, one {@link UploadStep} at a time. Each step is committed on its own so
 * that progress is visible while the job runs, and is logged with the document id only (never the title or file name).
 * The file bytes are held in memory until they pass every check, so an interrupted job cannot resume: it is marked
 * failed and the admin uploads the file again.
 */
@Component
public class LibraryUploadProcessor {

    private static final Logger log = LoggerFactory.getLogger(LibraryUploadProcessor.class);
    private static final Duration STALE = Duration.ofMinutes(10);
    private static final String INTERRUPTED_CODE = "UPLOAD_INTERRUPTED";
    private static final String INTERRUPTED_MESSAGE = "Quá trình xử lý bị gián đoạn. Hãy tải tài liệu lên lại.";

    /** Admin wording for the errors whose shared message speaks to a student. */
    private static final Map<String, String> ADMIN_MESSAGES = Map.of(
            "UNSUPPORTED_FILE_TYPE", "Chỉ hỗ trợ tệp PDF.",
            "FILE_CORRUPTED", "Không mở được tệp PDF này.",
            "PDF_ENCRYPTED", "PDF đang đặt mật khẩu. Hãy dùng bản không có mật khẩu.",
            "STORAGE_UNAVAILABLE", "Hệ thống chưa lưu được tệp. Hãy thử lại sau.");

    private final LibraryDocumentRepository documents;
    private final FileIntake intake;
    private final LibraryProperties properties;
    private final TransactionTemplate tx;
    private final KnowledgeIngestService knowledge;
    private final Executor executor;
    private final Instant startedAt = Instant.now();

    public LibraryUploadProcessor(LibraryDocumentRepository documents, FileIntake intake, LibraryProperties properties,
                                  TransactionTemplate tx, KnowledgeIngestService knowledge,
                                  @Qualifier("libraryExecutor") Executor executor) {
        this.documents = documents;
        this.intake = intake;
        this.properties = properties;
        this.tx = tx;
        this.knowledge = knowledge;
        this.executor = executor;
    }

    /** Must be called after the document row is committed. */
    public void submit(UUID documentId, byte[] content) {
        // The worker thread keeps the upload request's id, so all lines of one upload can be found together.
        Map<String, String> context = MDC.getCopyOfContextMap();
        try {
            executor.execute(() -> {
                if (context != null) {
                    MDC.setContextMap(context);
                }
                try {
                    process(documentId, content);
                } finally {
                    MDC.clear();
                }
            });
        } catch (RejectedExecutionException e) {
            fail(documentId, "UPLOAD_BUSY", "Hệ thống đang xử lý nhiều tài liệu. Hãy thử lại sau ít phút.");
        }
    }

    private void process(UUID documentId, byte[] content) {
        long started = System.nanoTime();
        try {
            var typed = run(documentId, UploadStep.CHECK_TYPE,
                    () -> intake.detect(content, EnumSet.of(FileTypeSniffer.Kind.PDF)));
            if (!advance(documentId)) {
                return;
            }
            var scanned = run(documentId, UploadStep.SAFETY_SCAN, () -> intake.scan(typed));
            if (!advance(documentId)) {
                return;
            }
            var inspected = run(documentId, UploadStep.CHECK_PDF,
                    () -> intake.inspect(scanned, properties.maxPdfPages()));
            if (!advance(documentId)) {
                return;
            }
            // Writing the file and marking the document ready share one transaction: a rollback removes the file.
            LibraryDocument ready = run(documentId, UploadStep.STORE, () -> tx.execute(status -> {
                LibraryDocument document = processing(documentId);
                if (document == null) {
                    return null;
                }
                FileIntake.StoredFile stored = intake.store(inspected);
                document.complete(stored.storageKey(), stored.mediaType(), stored.pageCount());
                return documents.saveAndFlush(document);
            }));
            if (ready != null) {
                log.info("Library upload {}: stored, {} pages, {} bytes, processed in {} ms", documentId,
                        ready.getPageCount(), ready.getSizeBytes(), millisSince(started));
                // Every stored upload goes on to the knowledge graph, in a separate queue.
                knowledge.queue(documentId);
            }
        } catch (ApiException e) {
            fail(documentId, e.getCode(), adminMessage(e));
        } catch (RuntimeException e) {
            log.error("Library upload {}: unexpected {}", documentId, e.getClass().getSimpleName());
            fail(documentId, "INTERNAL_ERROR", "Hệ thống gặp sự cố khi xử lý tệp. Hãy thử lại.");
        }
    }

    private String adminMessage(ApiException e) {
        if ("PDF_TOO_MANY_PAGES".equals(e.getCode())) {
            return "PDF vượt quá giới hạn " + properties.maxPdfPages() + " trang.";
        }
        return ADMIN_MESSAGES.getOrDefault(e.getCode(), e.getMessage());
    }

    private <T> T run(UUID documentId, UploadStep step, Supplier<T> task) {
        int number = step.ordinal() + 1;
        int total = UploadStep.values().length;
        log.info("Library upload {}: step {}/{} {} started", documentId, number, total, step);
        long started = System.nanoTime();
        T result = task.get();
        log.info("Library upload {}: step {}/{} {} done in {} ms", documentId, number, total, step,
                millisSince(started));
        return result;
    }

    private boolean advance(UUID documentId) {
        return Boolean.TRUE.equals(tx.execute(status -> {
            LibraryDocument document = processing(documentId);
            if (document == null) {
                return false;
            }
            document.advance();
            documents.save(document);
            return true;
        }));
    }

    private void fail(UUID documentId, String code, String message) {
        tx.executeWithoutResult(status -> {
            LibraryDocument document = processing(documentId);
            if (document == null) {
                return;
            }
            log.warn("Library upload {}: failed at step {}/{} {} with {}", documentId,
                    document.getCurrentStep().ordinal() + 1, UploadStep.values().length, document.getCurrentStep(),
                    code);
            document.fail(code, message);
            documents.save(document);
        });
    }

    private LibraryDocument processing(UUID documentId) {
        return documents.findById(documentId)
                .filter(d -> d.getStatus() == LibraryDocument.Status.PROCESSING)
                .orElse(null);
    }

    /** Jobs from before this start lost their file bytes with the old process. */
    @EventListener(ApplicationReadyEvent.class)
    public void failJobsFromPreviousRun() {
        failNotUpdatedSince(startedAt);
    }

    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT1M")
    public void failStaleJobs() {
        failNotUpdatedSince(Instant.now().minus(STALE));
    }

    private void failNotUpdatedSince(Instant before) {
        List<LibraryDocument> stale = documents.findProcessingNotUpdatedSince(before);
        stale.forEach(d -> fail(d.getId(), INTERRUPTED_CODE, INTERRUPTED_MESSAGE));
    }

    private static long millisSince(long startedNanos) {
        return (System.nanoTime() - startedNanos) / 1_000_000;
    }
}
