package com.aistudyguide.services.library;

import com.aistudyguide.common.config.KnowledgeProperties;
import com.aistudyguide.common.exception.ApiException;
import com.aistudyguide.common.lib.TextNormalizer;
import com.aistudyguide.dto.response.LibraryDocumentResponse;
import com.aistudyguide.entity.library.LibraryDocument;
import com.aistudyguide.entity.library.UploadStep;
import com.aistudyguide.repo.knowledge.KnowledgeGraphStore;
import com.aistudyguide.repo.library.LibraryDocumentRepository;
import com.aistudyguide.services.attachment.FileIntake;
import com.aistudyguide.services.knowledge.KnowledgeIngestService;
import com.aistudyguide.services.storage.StorageCleanup;
import java.util.List;
import java.util.UUID;
import org.neo4j.driver.exceptions.Neo4jException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** Admin document library. Stored files go on to the knowledge graph; nothing here is shown to students. */
@Service
public class LibraryDocumentService {

    private static final Logger log = LoggerFactory.getLogger(LibraryDocumentService.class);
    private static final int MAX_TITLE_CHARS = 200;

    private final LibraryDocumentRepository documents;
    private final FileIntake intake;
    private final LibraryUploadProcessor processor;
    private final StorageCleanup cleanup;
    private final LibraryProperties properties;
    private final KnowledgeIngestService knowledge;
    private final KnowledgeGraphStore graph;
    private final KnowledgeProperties knowledgeProperties;

    public LibraryDocumentService(LibraryDocumentRepository documents, FileIntake intake,
                                  LibraryUploadProcessor processor, StorageCleanup cleanup,
                                  LibraryProperties properties, KnowledgeIngestService knowledge,
                                  KnowledgeGraphStore graph, KnowledgeProperties knowledgeProperties) {
        this.documents = documents;
        this.intake = intake;
        this.processor = processor;
        this.cleanup = cleanup;
        this.properties = properties;
        this.knowledge = knowledge;
        this.graph = graph;
        this.knowledgeProperties = knowledgeProperties;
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

    /** Starts or retries the knowledge graph of a stored document. */
    public LibraryDocumentResponse buildGraph(UUID documentId) {
        LibraryDocument document = documents.findById(documentId).orElseThrow(ApiException::notFound);
        if (!document.canBuildGraph()) {
            throw new ApiException(HttpStatus.CONFLICT, "GRAPH_NOT_ALLOWED",
                    "Tài liệu đang xử lý hoặc đã có trong đồ thị.");
        }
        knowledge.queue(documentId);
        return LibraryDocumentResponse.from(documents.findById(documentId).orElseThrow(ApiException::notFound));
    }

    /** The graph goes first: if Neo4j cannot be reached nothing is deleted, so no orphan nodes are left behind. */
    private void deleteGraph(UUID documentId) {
        ApiException unavailable = new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "GRAPH_UNAVAILABLE",
                "Chưa kết nối được Neo4j nên chưa xóa được tài liệu. Hãy thử lại sau.");
        if (!knowledgeProperties.isConfigured()) {
            throw unavailable;
        }
        try {
            graph.delete(documentId);
        } catch (Neo4jException e) {
            log.warn("Library document {}: graph delete failed with {}", documentId, e.getClass().getSimpleName());
            throw unavailable;
        }
    }

    @Transactional
    public void delete(UUID documentId) {
        LibraryDocument document = documents.findById(documentId).orElseThrow(ApiException::notFound);
        if (document.getStatus() == LibraryDocument.Status.PROCESSING || document.isGraphRunning()) {
            throw new ApiException(HttpStatus.CONFLICT, "UPLOAD_IN_PROGRESS",
                    "Tài liệu đang được xử lý. Hãy đợi xong rồi xóa.");
        }
        if (document.isGraphWritten()) {
            deleteGraph(documentId);
        }
        documents.delete(document); // cascade: library_pages
        if (document.getStorageKey() != null) {
            cleanup.deleteAfterCommit(List.of(document.getStorageKey()));
        }
        log.info("Library document {} deleted", documentId);
    }
}
