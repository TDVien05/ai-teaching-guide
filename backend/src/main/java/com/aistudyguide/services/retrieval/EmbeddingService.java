package com.aistudyguide.services.retrieval;

import com.aistudyguide.entity.llm.LlmUsage;
import com.aistudyguide.repo.retrieval.ContentChunkStore;
import com.aistudyguide.services.llm.LlmException;
import com.aistudyguide.services.llm.LlmUsageRecorder;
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
 * Creates chunk embeddings in the background (backfill). Ingest never waits for embeddings: with missing configuration or
 * a provider error, chunks are still found by keyword and are embedded when the job runs again. Changing
 * {@code EMBEDDING_MODEL} re-embeds automatically.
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

    /** Schedules a backfill (several requests are merged into one run). */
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
            log.warn("Embedding backfill not scheduled: queue full");
            running.set(false);
        }
    }

    /** Embeds all missing chunks; returns the number embedded. Stops at the first error (the next job retries). */
    public int backfill() {
        if (!isConfigured()) {
            return 0;
        }
        long started = System.nanoTime();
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
        if (done > 0) {
            log.info("Embedding backfill: embedded={} durationMs={}", done, (System.nanoTime() - started) / 1_000_000);
        }
        return done;
    }

    /**
     * Vector for a search query. Empty if not configured, the daily semantic search limit is used up, or the provider fails:
     * search then falls back to keywords automatically.
     */
    public Optional<float[]> embedQuery(UUID userId, String query) {
        if (!isConfigured()) {
            return Optional.empty();
        }
        if (usage.countTaskToday(userId, LlmUsage.Task.EMBEDDING) >= properties.maxSearchesPerUserPerDay()) {
            log.info("Query embedding skipped: daily limit reached, using keyword search");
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
