package com.aistudyguide.services.knowledge;

import com.aistudyguide.common.config.KnowledgeProperties;
import com.aistudyguide.repo.knowledge.KnowledgeGraphStore;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * The only way knowledge graph content reaches tutor chat. It never makes a chat fail: without a configured or reachable
 * graph there is simply no result. Questions, titles and quotes are never logged.
 */
@Service
public class KnowledgeLookup {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeLookup.class);
    /** After a failure the graph is left alone for a while, so the following replies do not wait for a timeout. */
    static final Duration PAUSE_AFTER_FAILURE = Duration.ofSeconds(60);

    private final KnowledgeProperties properties;
    private final KnowledgeGraphStore graph;
    private final Clock clock;
    private volatile Instant pausedUntil = Instant.MIN;

    @Autowired
    public KnowledgeLookup(KnowledgeProperties properties, KnowledgeGraphStore graph) {
        this(properties, graph, Clock.systemUTC());
    }

    KnowledgeLookup(KnowledgeProperties properties, KnowledgeGraphStore graph, Clock clock) {
        this.properties = properties;
        this.graph = graph;
        this.clock = clock;
    }

    /**
     * @param message    the student's latest message
     * @param background the student's other text (assignment, earlier messages), never tutor replies
     */
    public KnowledgeMatch find(String message, List<String> background, Integer preferredGrade) {
        if (!properties.isConfigured()) {
            log.debug("Knowledge graph lookup skipped: not configured");
            return KnowledgeMatch.NONE;
        }
        if (clock.instant().isBefore(pausedUntil)) {
            log.info("Knowledge graph lookup skipped: paused after a failure");
            return KnowledgeMatch.NONE;
        }
        long started = System.nanoTime();
        try {
            KnowledgeMatch match = KnowledgeMatcher.match(graph.readCatalog(),
                    new KnowledgeMatcher.Query(message, background, preferredGrade));
            log.info("Knowledge graph lookup: status={} entries={} durationMs={}", match.status(),
                    match.entries().size(), (System.nanoTime() - started) / 1_000_000);
            return match;
        } catch (RuntimeException e) {
            pausedUntil = clock.instant().plus(PAUSE_AFTER_FAILURE);
            log.warn("Knowledge graph lookup failed: {}, pausing for {} s", e.getClass().getSimpleName(),
                    PAUSE_AFTER_FAILURE.toSeconds());
            return KnowledgeMatch.NONE;
        }
    }
}
