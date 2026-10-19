package com.aistudyguide.retrieval;

import com.aistudyguide.llm.LlmException;
import com.aistudyguide.llm.LlmUsage;
import com.aistudyguide.llm.LlmUsageRecorder;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

/**
 * Tạo embedding cho chunk ở nền (backfill). Ingest không bao giờ chờ embedding: thiếu cấu hình hoặc provider lỗi thì
 * chunk vẫn tìm được bằng keyword, và sẽ được embed bù khi job chạy lại. Đổi {@code EMBEDDING_MODEL} -> tự embed lại.
 */
@Service
public class EmbeddingService {

    private static final Logger log = LoggerFactory.getLogger(EmbeddingService.class);
    static final int MAX_BATCHES_PER_RUN = 50;

    private final EmbeddingClient client;
    private final ContentChunkStore store;
    private final EmbeddingProperties properties;
    private final LlmUsageRecorder usage;
    private final Executor executor;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public EmbeddingService(EmbeddingClient client, ContentChunkStore store, EmbeddingProperties properties,
                            LlmUsageRecorder usage, @Qualifier("embeddingExecutor") Executor executor) {
        this.client = client;
        this.store = store;
        this.properties = properties;
        this.usage = usage;
        this.executor = executor;
    }

    public boolean isConfigured() {
        return client.isConfigured();
    }

    public String model() {
        return client.model();
    }

    /** Xếp lịch backfill (gộp nhiều yêu cầu thành một lần chạy). */
    public void requestBackfill() {
        if (!isConfigured() || !running.compareAndSet(false, true)) {
            return;
        }
        try {
            executor.execute(() -> {
                try {
                    backfill();
                } finally {
                    running.set(false);
                }
            });
        } catch (RejectedExecutionException e) {
            running.set(false);
        }
    }

    /** Embed tất cả chunk còn thiếu; trả về số chunk đã embed. Dừng ở lỗi đầu tiên (job sau sẽ thử lại). */
    public int backfill() {
        if (!isConfigured()) {
            return 0;
        }
        int done = 0;
        for (int batch = 0; batch < MAX_BATCHES_PER_RUN; batch++) {
            List<ContentChunkStore.PendingChunk> pending = store.findNeedingEmbedding(model(), properties.batchSize());
            if (pending.isEmpty()) {
                break;
            }
            try {
                EmbeddingClient.EmbeddingBatch result = client.embed(
                        pending.stream().map(ContentChunkStore.PendingChunk::content).toList(), null);
                store.ensureVectorIndex(result.dimensions());
                for (int i = 0; i < pending.size(); i++) {
                    store.saveEmbedding(pending.get(i).id(), result.vectors().get(i), model());
                }
                done += pending.size();
            } catch (LlmException e) {
                log.warn("Embedding backfill stopped: {}", e.getKind());
                break;
            }
        }
        return done;
    }

    /**
     * Vector cho câu truy vấn. Rỗng nếu chưa cấu hình, hết lượt tìm kiếm ngữ nghĩa trong ngày hoặc provider lỗi:
     * khi đó tìm kiếm tự hạ cấp về keyword.
     */
    public Optional<float[]> embedQuery(UUID userId, String query) {
        if (!isConfigured()) {
            return Optional.empty();
        }
        if (usage.countTaskToday(userId, LlmUsage.Task.EMBEDDING) >= properties.maxSearchesPerUserPerDay()) {
            return Optional.empty();
        }
        try {
            return Optional.of(client.embed(List.of(query), userId).vectors().get(0));
        } catch (LlmException e) {
            log.warn("Query embedding failed: {}", e.getKind());
            return Optional.empty();
        }
    }
}
