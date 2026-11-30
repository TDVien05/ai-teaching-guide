package com.aistudyguide.services.knowledge;

import com.aistudyguide.common.config.KnowledgeProperties;
import com.aistudyguide.common.lib.Taxonomy;
import com.aistudyguide.common.lib.TextNormalizer;
import com.aistudyguide.entity.library.GraphStep;
import com.aistudyguide.entity.library.LibraryDocument;
import com.aistudyguide.entity.library.LibraryPage;
import com.aistudyguide.entity.library.UploadStep;
import com.aistudyguide.entity.llm.LlmUsage;
import com.aistudyguide.repo.knowledge.GraphDocument;
import com.aistudyguide.repo.knowledge.KnowledgeGraphStore;
import com.aistudyguide.repo.knowledge.LibraryPageRepository;
import com.aistudyguide.repo.library.LibraryDocumentRepository;
import com.aistudyguide.services.attachment.PdfInspector;
import com.aistudyguide.services.llm.LlmException;
import com.aistudyguide.services.llm.ModelCapabilities;
import com.aistudyguide.services.llm.OpenRouterChatClient;
import com.aistudyguide.services.llm.PromptTemplates;
import com.aistudyguide.services.storage.StorageService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Consumer;
import java.util.function.Function;
import org.neo4j.driver.exceptions.Neo4jException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Builds the knowledge graph of a stored admin document: {@link GraphStep}s run in their own single-thread pool.
 * Every page transcription is saved as soon as it is read, so a retried or interrupted job only pays for the missing
 * pages. Jobs interrupted by a restart are resumed. A failure here never changes the stored file.
 * Logs contain the document id, step, page numbers, durations and token cost, never page text or titles.
 */
@Service
public class KnowledgeIngestService {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeIngestService.class);
    private static final float RENDER_DPI = 150f;
    private static final int MAX_IMAGE_SIDE = 2000;
    private static final int MAX_PAGE_CHARS = 20_000;
    private static final int ATTEMPTS = 3;

    /** The graph task that failed, with a message for the admin. */
    private static final class IngestFailure extends RuntimeException {
        private final String code;

        IngestFailure(String code, String message) {
            super(message);
            this.code = code;
        }
    }

    private final LibraryDocumentRepository documents;
    private final LibraryPageRepository pages;
    private final StorageService storage;
    private final OpenRouterChatClient chat;
    private final ModelCapabilities capabilities;
    private final PromptTemplates prompts;
    private final ObjectMapper objectMapper;
    private final KnowledgeGraphStore graph;
    private final KnowledgeProperties properties;
    private final TransactionTemplate tx;
    private final Executor executor;
    /** Documents queued or running in this process. */
    private final Set<UUID> active = ConcurrentHashMap.newKeySet();
    private volatile boolean stopping;

    public KnowledgeIngestService(LibraryDocumentRepository documents, LibraryPageRepository pages,
                                  StorageService storage, OpenRouterChatClient chat, ModelCapabilities capabilities,
                                  PromptTemplates prompts, ObjectMapper objectMapper, KnowledgeGraphStore graph,
                                  KnowledgeProperties properties, TransactionTemplate tx,
                                  @Qualifier("knowledgeExecutor") Executor executor) {
        this.documents = documents;
        this.pages = pages;
        this.storage = storage;
        this.chat = chat;
        this.capabilities = capabilities;
        this.prompts = prompts;
        this.objectMapper = objectMapper;
        this.graph = graph;
        this.properties = properties;
        this.tx = tx;
        this.executor = executor;
    }

    /**
     * Queues a stored document that has no graph yet (or whose graph failed). When the graph or the AI is not
     * configured the document stays stored with a note; nothing is faked.
     */
    public void queue(UUID documentId) {
        boolean queued = Boolean.TRUE.equals(tx.execute(status -> {
            LibraryDocument document = documents.findById(documentId).orElse(null);
            if (document == null || !document.canBuildGraph()) {
                return false;
            }
            if (!properties.isConfigured()) {
                document.graphNotStarted("KNOWLEDGE_GRAPH_NOT_CONFIGURED", "Đồ thị tri thức (Neo4j) chưa được cấu hình.");
            } else if (!chat.isConfigured()) {
                document.graphNotStarted("LLM_NOT_CONFIGURED", "Mô hình AI chưa được cấu hình nên chưa dựng được đồ thị.");
            } else {
                document.graphQueued();
            }
            documents.save(document);
            return document.isGraphRunning();
        }));
        if (queued) {
            log.info("Knowledge graph {}: queued", documentId);
            submit(documentId);
        }
    }

    private void submit(UUID documentId) {
        if (!active.add(documentId)) {
            return;
        }
        Map<String, String> context = MDC.getCopyOfContextMap();
        try {
            executor.execute(() -> {
                if (context != null) {
                    MDC.setContextMap(context);
                }
                try {
                    process(documentId);
                } finally {
                    active.remove(documentId);
                    MDC.clear();
                }
            });
        } catch (RejectedExecutionException e) {
            // Stays QUEUED; the scheduled job submits it again.
            active.remove(documentId);
            log.warn("Knowledge graph {}: queue full, will retry", documentId);
        }
    }

    /** Jobs left over from a restart, and queued jobs that did not fit in the queue. */
    @EventListener(ApplicationReadyEvent.class)
    public void resumeOnStartup() {
        resume();
    }

    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT1M")
    public void resume() {
        documents.findGraphRunningIds().forEach(this::submit);
    }

    @EventListener(ContextClosedEvent.class)
    void onShutdown() {
        stopping = true;
    }

    private void process(UUID documentId) {
        LibraryDocument document = documents.findById(documentId).orElse(null);
        if (document == null || !document.isGraphRunning()) {
            return;
        }
        long started = System.nanoTime();
        try {
            startStep(documentId, GraphStep.TRANSCRIBE);
            SortedMap<Integer, String> transcriptions = transcribe(document);
            finishStep(documentId, GraphStep.TRANSCRIBE, started);

            long extractStarted = System.nanoTime();
            startStep(documentId, GraphStep.EXTRACT);
            Extraction extraction = extract(document, transcriptions);
            finishStep(documentId, GraphStep.EXTRACT, extractStarted);

            long buildStarted = System.nanoTime();
            startStep(documentId, GraphStep.BUILD_GRAPH);
            update(documentId, LibraryDocument::graphWriting);
            try {
                graph.replace(extraction.graph());
            } catch (Neo4jException e) {
                log.warn("Knowledge graph {}: Neo4j error {}", documentId, e.getClass().getSimpleName());
                throw new IngestFailure("GRAPH_UNAVAILABLE", "Không ghi được vào Neo4j. Kiểm tra Neo4j rồi thử lại.");
            }
            finishStep(documentId, GraphStep.BUILD_GRAPH, buildStarted);

            List<GraphDocument.LessonNode> lessons = extraction.graph().lessons();
            int texts = lessons.stream().mapToInt(l -> l.texts().size()).sum();
            int exercises = lessons.stream().mapToInt(l -> l.exercises().size()).sum();
            update(documentId, d -> d.graphReady(lessons.size(), texts, exercises, extraction.dropped()));
            log.info("Knowledge graph {}: ready, {} lessons, {} texts, {} exercises, {} unverified dropped, {} ms",
                    documentId, lessons.size(), texts, exercises, extraction.dropped(), millisSince(started));
        } catch (IngestFailure e) {
            fail(documentId, e.code, e.getMessage());
        } catch (LlmException e) {
            fail(documentId, "AI_" + e.getKind().name(), aiMessage(e.getKind()));
        } catch (Exception e) {
            log.error("Knowledge graph {}: unexpected {}", documentId, e.getClass().getSimpleName());
            fail(documentId, "INTERNAL_ERROR", "Hệ thống gặp sự cố khi dựng đồ thị. Hãy thử lại.");
        }
    }

    private SortedMap<Integer, String> transcribe(LibraryDocument document) throws IOException {
        UUID id = document.getId();
        int total = document.getPageCount();
        if (total > properties.maxPages()) {
            throw new IngestFailure("KNOWLEDGE_TOO_MANY_PAGES", "Tài liệu có " + total + " trang, vượt giới hạn "
                    + properties.maxPages() + " trang cho đồ thị tri thức.");
        }
        PromptTemplates.Prompt prompt = prompts.get("kg-transcribe-page");
        pages.deleteOutdated(id, chat.model(), prompt.version());
        SortedMap<Integer, String> result = new TreeMap<>();
        pages.findByDocumentIdOrderByPageNumber(id).forEach(p -> result.put(p.getPageNumber(), p.getContent()));
        update(id, d -> d.graphPages(result.size()));
        if (result.size() == total) {
            return result;
        }
        if (capabilities.supportsImageInput().filter(v -> !v).isPresent()) {
            throw new IngestFailure("VISION_NOT_SUPPORTED", "Mô hình AI đang dùng không đọc được ảnh.");
        }
        try (PdfInspector pdf = PdfInspector.open(storage.read(document.getStorageKey()))) {
            for (int number = 1; number <= total; number++) {
                if (result.containsKey(number)) {
                    continue;
                }
                byte[] png = pdf.renderPng(number - 1, RENDER_DPI, MAX_IMAGE_SIDE);
                List<Map<String, Object>> messages = List.of(
                        Map.of("role", "system", "content", prompt.text()),
                        Map.of("role", "user", "content", List.of(Map.of("type", "image_url", "image_url",
                                Map.of("url", "data:image/png;base64," + Base64.getEncoder().encodeToString(png))))));
                long started = System.nanoTime();
                Reply<String> reply = ask(document, messages, Duration.ofSeconds(150), content -> {
                    String text = TextNormalizer.normalizeOrNull(content);
                    // An empty page is possible (for example a blank sheet); keep a marker instead of failing.
                    return text == null ? "" : text.substring(0, Math.min(text.length(), MAX_PAGE_CHARS));
                });
                pages.save(new LibraryPage(id, number, reply.value(), chat.model(), prompt.version()));
                result.put(number, reply.value());
                update(id, d -> d.graphPages(result.size()));
                log.info("Knowledge graph {}: page {}/{} read in {} ms, cost {}", id, number, total,
                        millisSince(started), reply.cost());
            }
        } catch (PdfInspector.InvalidPdfException e) {
            throw new IngestFailure("FILE_CORRUPTED", "Không mở lại được tệp PDF đã lưu.");
        }
        return result;
    }

    private record Extraction(GraphDocument graph, int dropped) {
    }

    private Extraction extract(LibraryDocument document, SortedMap<Integer, String> transcriptions) {
        Map<Integer, ExerciseSections.Lesson> lessons = ExerciseSections.lessons(transcriptions);
        if (lessons.isEmpty()) {
            throw new IngestFailure("NO_LESSON_FOUND",
                    "Không tìm thấy bài học có tiêu đề dạng “Bài 1” nên chưa tạo được đồ thị.");
        }
        PromptTemplates.Prompt prompt = prompts.get("kg-extract-lesson");
        String system = Taxonomy.fill(prompt.text());
        List<GraphDocument.LessonNode> nodes = new ArrayList<>();
        int dropped = 0;
        for (ExerciseSections.Lesson lesson : lessons.values()) {
            StringBuilder content = new StringBuilder();
            lesson.pages().forEach((number, text) ->
                    content.append("<trang so=\"").append(number).append("\">\n").append(text).append("</trang>\n"));
            long started = System.nanoTime();
            Reply<JsonNode> reply = ask(document, List.of(
                    Map.of("role", "system", "content", system),
                    Map.of("role", "user", "content", content.toString())), Duration.ofSeconds(180), this::parseJson);
            ExtractionValidator.Result checked = ExtractionValidator.validate(reply.value(), lesson.pages());
            dropped += checked.dropped();
            log.info("Knowledge graph {}: lesson {} extracted in {} ms, {} texts, {} exercises, {} dropped, cost {}",
                    document.getId(), lesson.number(), millisSince(started), checked.texts().size(),
                    checked.exercises().size(), checked.dropped(), reply.cost());
            String title = lesson.title().isBlank() ? "Bài " + lesson.number() : lesson.title();
            nodes.add(new GraphDocument.LessonNode(lesson.number(), title, checked.texts(), checked.exercises()));
        }
        if (nodes.stream().allMatch(l -> l.exercises().isEmpty())) {
            throw new IngestFailure("NO_EXERCISE_FOUND", "Không xác minh được bài tập nào nên chưa tạo đồ thị.");
        }
        return new Extraction(
                new GraphDocument(document.getId(), document.getTitle(), document.getGrade(), nodes), dropped);
    }

    private record Reply<T>(T value, Object cost) {
    }

    /** One model call, retried a few times for errors that can pass: timeouts, busy provider, unusable replies. */
    private <T> Reply<T> ask(LibraryDocument document, List<Map<String, Object>> messages, Duration timeout,
                             Function<String, T> parse) {
        for (int attempt = 1; ; attempt++) {
            if (stopping) {
                throw new LlmException(LlmException.Kind.PROVIDER_ERROR, "stopping");
            }
            try {
                OpenRouterChatClient.ChatResult result = chat.chat(new OpenRouterChatClient.ChatCall(
                        LlmUsage.Task.KNOWLEDGE, document.getUploadedBy(), null, messages, 8000,
                        OpenRouterChatClient.Options.longDocumentTask(timeout)));
                return new Reply<>(parse.apply(result.content()), result.cost());
            } catch (LlmException e) {
                boolean temporary = e.isTransient() || e.getKind() == LlmException.Kind.TIMEOUT
                        || e.getKind() == LlmException.Kind.BAD_RESPONSE;
                if (!temporary || attempt >= ATTEMPTS) {
                    throw e;
                }
                log.warn("Knowledge graph {}: AI call failed with {}, attempt {}/{}", document.getId(), e.getKind(),
                        attempt, ATTEMPTS);
                pause(attempt);
            }
        }
    }

    private JsonNode parseJson(String reply) {
        int start = reply.indexOf('{');
        int end = reply.lastIndexOf('}');
        if (start >= 0 && end > start) {
            try {
                JsonNode node = objectMapper.readTree(reply.substring(start, end + 1));
                if (node.path("exercises").isArray()) {
                    return node;
                }
            } catch (IOException e) {
                // fall through to the error below
            }
        }
        throw new LlmException(LlmException.Kind.BAD_RESPONSE, "invalid extraction json");
    }

    private static void pause(int attempt) {
        try {
            Thread.sleep(1000L * attempt);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static String aiMessage(LlmException.Kind kind) {
        return switch (kind) {
            case AUTH_ERROR -> "Khóa OpenRouter không hợp lệ.";
            case INSUFFICIENT_CREDITS -> "Tài khoản OpenRouter không đủ số dư.";
            case MODEL_UNAVAILABLE -> "Mô hình AI đang cấu hình không dùng được.";
            default -> "Dịch vụ AI gặp lỗi. Bấm “Thử lại”, các trang đã đọc không phải đọc lại.";
        };
    }

    private void startStep(UUID id, GraphStep step) {
        update(id, d -> d.graphStarted(step));
        log.info("Knowledge graph {}: step {}/{} {} started", id, number(step), total(), step);
    }

    private void finishStep(UUID id, GraphStep step, long started) {
        log.info("Knowledge graph {}: step {}/{} {} done in {} ms", id, number(step), total(), step,
                millisSince(started));
    }

    private static int number(GraphStep step) {
        return UploadStep.values().length + step.ordinal() + 1;
    }

    private static int total() {
        return UploadStep.values().length + GraphStep.values().length;
    }

    private void update(UUID id, Consumer<LibraryDocument> change) {
        tx.executeWithoutResult(status -> documents.findById(id).ifPresent(document -> {
            change.accept(document);
            documents.save(document);
        }));
    }

    private void fail(UUID id, String code, String message) {
        if (stopping) {
            // The job stays running in the database and resumes after the restart.
            log.info("Knowledge graph {}: interrupted by shutdown, will resume", id);
            return;
        }
        update(id, d -> {
            log.warn("Knowledge graph {}: failed at {} with {}", id, d.getGraphStep(), code);
            d.graphFailed(code, message);
        });
    }

    private static long millisSince(long startedNanos) {
        return (System.nanoTime() - startedNanos) / 1_000_000;
    }
}
