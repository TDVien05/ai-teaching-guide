package com.aistudyguide.services.analytics;

import com.aistudyguide.dto.response.Statistics;
import com.aistudyguide.repo.analytics.StatisticsRepository;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Basic learning statistics computed directly from source tables (PROJECT.md §10). There is no "smart score";
 * completed steps are the ones the student marked THEMSELVES.
 */
@Service
public class StatisticsService {

    private static final Logger log = LoggerFactory.getLogger(StatisticsService.class);

    private static final String NOTE =
            "Số bước hoàn thành là do em tự đánh dấu, không phải điểm số hay đánh giá của AI.";

    private final StatisticsRepository statistics;

    public StatisticsService(StatisticsRepository statistics) {
        this.statistics = statistics;
    }

    public Statistics statistics(UUID userId) {
        log.debug("Loading statistics");
        return statistics.load(userId, NOTE);
    }
}
