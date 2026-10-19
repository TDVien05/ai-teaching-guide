package com.aistudyguide.attachment;

import com.aistudyguide.retrieval.EmbeddingService;
import com.aistudyguide.storage.StorageCleanup;
import com.aistudyguide.storage.StorageService;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Job nền:
 * <ul>
 *   <li>mỗi phút: nhận lại tệp PENDING, trả tệp PROCESSING bị treo (> 15 phút, ví dụ container restart) về hàng đợi,
 *       embed bù chunk còn thiếu vector;</li>
 *   <li>mỗi giờ: xoá file gốc đã hết hạn lưu ({@code UPLOAD_RETENTION_DAYS}), dọn file mồ côi không còn bản ghi DB.</li>
 * </ul>
 */
@Component
public class AttachmentMaintenance {

    private static final Logger log = LoggerFactory.getLogger(AttachmentMaintenance.class);
    static final Duration STALE_PROCESSING = Duration.ofMinutes(15);
    static final Duration ORPHAN_GRACE = Duration.ofHours(1);

    private final AttachmentRepository attachments;
    private final AttachmentProcessor processor;
    private final EmbeddingService embeddings;
    private final StorageService storage;
    private final StorageCleanup cleanup;
    private final TransactionTemplate tx;

    public AttachmentMaintenance(AttachmentRepository attachments, AttachmentProcessor processor,
                                 EmbeddingService embeddings, StorageService storage, StorageCleanup cleanup,
                                 TransactionTemplate tx) {
        this.attachments = attachments;
        this.processor = processor;
        this.embeddings = embeddings;
        this.storage = storage;
        this.cleanup = cleanup;
        this.tx = tx;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        resumeQueue();
    }

    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT1M")
    public void resumeQueue() {
        Integer requeued = tx.execute(s -> attachments.requeueStale(Instant.now().minus(STALE_PROCESSING)));
        if (requeued != null && requeued > 0) {
            log.info("Requeued {} stale attachment(s)", requeued);
        }
        List<UUID> pending = attachments.findPendingIds();
        pending.forEach(processor::submit);
        embeddings.requestBackfill();
    }

    @Scheduled(initialDelayString = "PT2M", fixedDelayString = "PT1H")
    public void cleanupFiles() {
        Instant now = Instant.now();
        int expired = 0;
        for (Attachment a : attachments.findExpiredWithFile(now)) {
            cleanup.deleteNow(List.of(a.getStorageKey()));
            tx.executeWithoutResult(s -> attachments.findById(a.getId()).ifPresent(fresh -> {
                fresh.markFileDeleted(now);
                attachments.save(fresh);
            }));
            expired++;
        }
        int orphans = 0;
        try {
            List<String> keys = storage.listKeys(now.minus(ORPHAN_GRACE));
            for (int i = 0; i < keys.size(); i += 500) {
                List<String> batch = keys.subList(i, Math.min(keys.size(), i + 500));
                Set<String> known = new HashSet<>(attachments.findExistingKeys(batch));
                List<String> orphanKeys = batch.stream().filter(k -> !known.contains(k)).toList();
                cleanup.deleteNow(orphanKeys);
                orphans += orphanKeys.size();
            }
        } catch (IOException e) {
            log.warn("Orphan sweep failed: {}", e.getClass().getSimpleName());
        }
        if (expired + orphans > 0) {
            log.info("File cleanup: {} expired, {} orphan(s) removed", expired, orphans);
        }
    }
}
