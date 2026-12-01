package com.aistudyguide.services.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.aistudyguide.common.config.KnowledgeProperties;
import com.aistudyguide.repo.knowledge.KnowledgeGraphStore;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class KnowledgeLookupTest {

    private final KnowledgeGraphStore graph = mock(KnowledgeGraphStore.class);
    private final Clock clock = mock(Clock.class);

    @Test
    void anUnconfiguredGraphIsNeverRead() {
        KnowledgeLookup lookup = new KnowledgeLookup(new KnowledgeProperties("", "", "", 0), graph, clock);

        assertThat(lookup.find("bài 1", List.of(), 6)).isEqualTo(KnowledgeMatch.NONE);
        verifyNoInteractions(graph);
    }

    @Test
    void aFailureReturnsNothingAndPausesTheGraph() {
        Instant start = Instant.parse("2026-12-01T00:00:00Z");
        when(clock.instant()).thenReturn(start);
        when(graph.readCatalog()).thenThrow(new IllegalStateException("down"));
        KnowledgeLookup lookup = new KnowledgeLookup(
                new KnowledgeProperties("bolt://localhost:7687", "neo4j", "secret", 0), graph, clock);

        assertThat(lookup.find("bài 1", List.of(), 6)).isEqualTo(KnowledgeMatch.NONE);
        assertThat(lookup.find("bài 1", List.of(), 6)).isEqualTo(KnowledgeMatch.NONE);
        verify(graph, times(1)).readCatalog();

        // The pause is over once more than a minute has passed.
        when(clock.instant()).thenReturn(start.plus(KnowledgeLookup.PAUSE_AFTER_FAILURE).plusSeconds(1));
        lookup.find("bài 1", List.of(), 6);
        verify(graph, times(2)).readCatalog();
    }
}
