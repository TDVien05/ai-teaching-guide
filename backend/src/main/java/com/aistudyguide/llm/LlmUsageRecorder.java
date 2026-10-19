package com.aistudyguide.llm;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Ghi {@code llm_usage} (chỉ metadata) và kiểm tra quota theo ngày (giờ Việt Nam).
 * Quota {@code LLM_MAX_REQUESTS_PER_USER_PER_DAY} tính các tác vụ sinh nội dung/vision; embedding có giới hạn riêng.
 */
@Component
public class LlmUsageRecorder {

    private static final Logger log = LoggerFactory.getLogger(LlmUsageRecorder.class);
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

    private final LlmUsageRepository repository;
    private final LlmProperties properties;

    public LlmUsageRecorder(LlmUsageRepository repository, LlmProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    public void record(UUID userId, UUID assignmentId, LlmUsage.Task task, String model, String outcome,
                       Integer inputTokens, Integer outputTokens, long latencyMs, BigDecimal cost) {
        try {
            repository.save(new LlmUsage(userId, assignmentId, task, model == null ? "" : model, outcome,
                    inputTokens, outputTokens, (int) Math.min(latencyMs, Integer.MAX_VALUE), cost));
        } catch (RuntimeException e) {
            // Không để lỗi ghi metadata làm hỏng luồng chính (ví dụ user vừa bị xoá).
            log.warn("Could not record llm usage: {}", e.getClass().getSimpleName());
        }
    }

    /** Ném {@code QUOTA_EXCEEDED} nếu học sinh đã dùng hết lượt AI hôm nay. */
    public void checkGenerationQuota(UUID userId) {
        if (userId == null) {
            return;
        }
        long used = repository.countGenerationSince(userId, startOfToday());
        if (used >= properties.maxRequestsPerUserPerDay()) {
            throw new LlmException(LlmException.Kind.QUOTA_EXCEEDED, "daily limit");
        }
    }

    public long countTaskToday(UUID userId, LlmUsage.Task task) {
        return repository.countByUserIdAndTaskAndCreatedAtGreaterThanEqual(userId, task.name(), startOfToday());
    }

    static Instant startOfToday() {
        return LocalDate.now(VIETNAM).atStartOfDay(VIETNAM).toInstant();
    }
}
