package com.aistudyguide.services.llm;

import com.aistudyguide.entity.llm.LlmUsage;
import com.aistudyguide.repo.llm.LlmUsageRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Writes {@code llm_usage} (metadata only) and checks the daily quota (Vietnam time).
 * The quota {@code LLM_MAX_REQUESTS_PER_USER_PER_DAY} counts generation and vision tasks; embedding has its own limit.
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
            // Do not let a metadata write error break the main flow (e.g. the user was just deleted).
            log.warn("Could not record llm usage: {}", e.getClass().getSimpleName());
        }
    }

    /** Throws {@code QUOTA_EXCEEDED} if the student has used up today's AI requests. */
    public void checkGenerationQuota(UUID userId) {
        if (userId == null) {
            return;
        }
        long used = repository.countGenerationSince(userId, startOfToday());
        if (used >= properties.maxRequestsPerUserPerDay()) {
            log.warn("AI daily quota reached: used={} limit={}", used, properties.maxRequestsPerUserPerDay());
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
