package com.aistudyguide.services.library;

import com.aistudyguide.common.exception.ApiException;
import com.aistudyguide.common.lib.TextNormalizer;
import com.aistudyguide.dto.response.LibraryDocumentResponse;
import com.aistudyguide.entity.library.LibraryDocument;
import com.aistudyguide.entity.library.UploadStep;
import com.aistudyguide.repo.library.LibraryDocumentRepository;
import com.aistudyguide.services.attachment.FileIntake;
import com.aistudyguide.services.storage.StorageCleanup;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** Admin document library. Nothing here is shown to students. */
@Service
public class LibraryDocumentService {

    private static final Logger log = LoggerFactory.getLogger(LibraryDocumentService.class);
    private static final int MAX_TITLE_CHARS = 200;

    private final LibraryDocumentRepository documents;
    private final FileIntake intake;
    private final LibraryUploadProcessor processor;
    private final StorageCleanup cleanup;
    private final LibraryProperties properties;

    public LibraryDocumentService(LibraryDocumentRepository documents, FileIntake intake,
                                  LibraryUploadProcessor processor, StorageCleanup cleanup,
                                  LibraryProperties properties) {
        this.documents = documents;
        this.intake = intake;
        this.processor = processor;
        this.cleanup = cleanup;
        this.properties = properties;
    }

    /**
     * Checks what can be rejected immediately, saves the document as processing and starts the background job.
     * Deliberately not transactional: the row must be committed before the worker looks for it.
     */
    public LibraryDocumentResponse upload(UUID adminId, String title, Integer grade, MultipartFile file) {
        byte[] content;
        String cleanTitle = TextNormalizer.normalizeOrNull(title);
        try {
            if (cleanTitle == null || cleanTitle.length() > MAX_TITLE_CHARS) {
                throw ApiException.badRequest("VALIDATION_ERROR",
                        "Tên tài liệu cần có từ 1 đến " + MAX_TITLE_CHARS + " ký tự.");
            }
            if (grade == null || grade < 6 || grade > 9) {
                throw ApiException.badRequest("VALIDATION_ERROR", "Lớp phải từ 6 đến 9.");
            }
            content = intake.read(file, new FileIntake.Limits(
                    properties.maxFileBytes(), properties.maxFileMb(), properties.maxPdfPages()));
        } catch (ApiException e) {
            log.warn("Library upload rejected at step 1/{} {} with {}", UploadStep.values().length,
                    UploadStep.RECEIVE, e.getCode());
            throw e;
        }
        LibraryDocument document = documents.saveAndFlush(
                new LibraryDocument(cleanTitle, grade, content.length, adminId));
        log.info("Library upload {}: step 1/{} {} done, {} bytes", document.getId(), UploadStep.values().length,
                UploadStep.RECEIVE, content.length);
        LibraryDocumentResponse accepted = LibraryDocumentResponse.from(document);
        processor.submit(document.getId(), content);
        return accepted;
    }

    @Transactional(readOnly = true)
    public List<LibraryDocumentResponse> list() {
        return documents.findAllByOrderByCreatedAtDesc().stream().map(LibraryDocumentResponse::from).toList();
    }

    @Transactional
    public void delete(UUID documentId) {
        LibraryDocument document = documents.findById(documentId).orElseThrow(ApiException::notFound);
        if (document.getStatus() == LibraryDocument.Status.PROCESSING) {
            throw new ApiException(HttpStatus.CONFLICT, "UPLOAD_IN_PROGRESS",
                    "Tài liệu đang được xử lý. Hãy đợi xong rồi xóa.");
        }
        documents.delete(document);
        if (document.getStorageKey() != null) {
            cleanup.deleteAfterCommit(List.of(document.getStorageKey()));
        }
        log.info("Library document {} deleted", documentId);
    }
}
