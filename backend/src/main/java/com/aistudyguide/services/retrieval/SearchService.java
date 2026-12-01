package com.aistudyguide.services.retrieval;

import com.aistudyguide.common.exception.ApiException;
import com.aistudyguide.common.lib.TextFolding;
import com.aistudyguide.repo.assignment.AssignmentMetaRepository;
import com.aistudyguide.repo.assignment.AssignmentMetaRepository.AssignmentMeta;
import com.aistudyguide.repo.retrieval.ContentChunkStore;
import com.aistudyguide.repo.retrieval.ContentChunkStore.ChunkHit;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Hybrid search over the student's OWN content: full-text (accent-insensitive) + vector (pgvector),
 * merged with Reciprocal Rank Fusion. Falls back to keywords when there are no embeddings.
 */
@Service
public class SearchService {

    private static final Logger log = LoggerFactory.getLogger(SearchService.class);

    public enum MatchType { KEYWORD, SEMANTIC }

    public enum Mode { HYBRID, KEYWORD_ONLY }

    public record ScoredChunk(ChunkHit chunk, double score, Set<MatchType> matchedBy) {
    }

    public record SearchHit(UUID assignmentId, String title, String subject, Integer grade, String status,
                            Instant updatedAt, ContentChunkStore.Source source, Integer pageNumber,
                            ContentChunkStore.ContentType contentType, String snippet, Set<MatchType> matchedBy,
                            double score) {
    }

    public record SearchResponse(String query, Mode mode, List<SearchHit> hits) {
    }

    static final int RRF_K = 60;
    static final int CANDIDATES = 40;
    static final double MIN_SIMILARITY = 0.2;
    static final int MAX_TOKENS = 8;
    static final int SNIPPET_CHARS = 220;

    private final ContentChunkStore store;
    private final EmbeddingService embeddings;
    private final AssignmentMetaRepository assignmentMeta;

    public SearchService(ContentChunkStore store, EmbeddingService embeddings,
                         AssignmentMetaRepository assignmentMeta) {
        this.store = store;
        this.embeddings = embeddings;
        this.assignmentMeta = assignmentMeta;
    }

    public SearchResponse search(UUID userId, String query, int limit) {
        List<String> tokens = tokens(query);
        if (tokens.isEmpty()) {
            throw ApiException.badRequest("QUERY_REQUIRED", "Em hãy nhập từ khoá cần tìm.");
        }
        HybridResult result = hybrid(userId, null, query, tokens, CANDIDATES);

        // Show only the best-matching passage for each assignment.
        Map<UUID, ScoredChunk> best = new LinkedHashMap<>();
        for (ScoredChunk sc : result.ranked()) {
            best.putIfAbsent(sc.chunk().assignmentId(), sc);
        }
        List<ScoredChunk> top = best.values().stream().limit(Math.max(1, Math.min(limit, 20))).toList();
        Map<UUID, AssignmentMeta> meta = assignmentMeta.loadMeta(userId, top.stream().map(s -> s.chunk().assignmentId()).toList());

        List<SearchHit> hits = new ArrayList<>();
        for (ScoredChunk sc : top) {
            AssignmentMeta m = meta.get(sc.chunk().assignmentId());
            if (m == null) {
                continue;
            }
            ChunkHit c = sc.chunk();
            hits.add(new SearchHit(c.assignmentId(), m.title(), m.subject(), m.grade(), m.status(), m.updatedAt(),
                    c.source(), c.pageNumber(), c.contentType(), snippet(c.content(), tokens), sc.matchedBy(),
                    Math.round(sc.score() * 10_000) / 10_000.0));
        }
        return new SearchResponse(query, result.mode(), hits);
    }

    /**
     * Retrieves context within ONE assignment (for roadmap/guidance generation in Phases 2–3):
     * the prompt passages, page content and figure descriptions most relevant to {@code query}.
     */
    public List<ScoredChunk> retrieveContext(UUID userId, UUID assignmentId, String query, int k) {
        List<String> tokens = tokens(query);
        if (tokens.isEmpty()) {
            return List.of();
        }
        return hybrid(userId, assignmentId, query, tokens, Math.max(k * 3, 10)).ranked().stream().limit(k).toList();
    }

    /**
     * Ranked passages of the student's own content for tutor chat. The filter is applied to all candidates, so the caller
     * can cut to its own size afterwards.
     *
     * @param assignmentId  {@code null} searches all of this student's assignments
     * @param keywordQuery  the words to match
     * @param semanticQuery the text to embed; {@code null} searches by keyword only
     */
    public List<ScoredChunk> chatCandidates(UUID userId, UUID assignmentId, String keywordQuery, String semanticQuery,
                                            Predicate<ChunkHit> filter) {
        List<String> tokens = tokens(keywordQuery);
        if (tokens.isEmpty()) {
            return List.of();
        }
        return hybrid(userId, assignmentId, semanticQuery, tokens, CANDIDATES).ranked().stream()
                .filter(c -> filter.test(c.chunk()))
                .toList();
    }

    private record HybridResult(List<ScoredChunk> ranked, Mode mode) {
    }

    private HybridResult hybrid(UUID userId, UUID assignmentId, String query, List<String> tokens, int candidates) {
        long started = System.nanoTime();
        List<ChunkHit> keyword = store.keywordSearch(userId, assignmentId, String.join(" & ", prefixed(tokens)), candidates);
        if (keyword.isEmpty() && tokens.size() > 1) {
            keyword = store.keywordSearch(userId, assignmentId, String.join(" | ", prefixed(tokens)), candidates);
        }
        List<ChunkHit> semantic = List.of();
        Mode mode = Mode.KEYWORD_ONLY;
        Optional<float[]> vector = query == null ? Optional.empty() : embeddings.embedQuery(userId, query);
        if (vector.isPresent()) {
            mode = Mode.HYBRID;
            semantic = store.vectorSearch(userId, assignmentId, vector.get(), embeddings.model(), candidates).stream()
                    .filter(h -> h.score() >= MIN_SIMILARITY)
                    .toList();
        }
        log.info("Content search: scope={} mode={} keywordHits={} semanticHits={} durationMs={}",
                assignmentId == null ? "all" : "assignment", mode, keyword.size(), semantic.size(),
                (System.nanoTime() - started) / 1_000_000);
        return new HybridResult(fuse(keyword, semantic), mode);
    }

    /** Reciprocal Rank Fusion: score = Σ 1 / (k + rank). Stable when the two scoring scales differ. */
    static List<ScoredChunk> fuse(List<ChunkHit> keyword, List<ChunkHit> semantic) {
        Map<UUID, double[]> scores = new LinkedHashMap<>();
        Map<UUID, ChunkHit> chunks = new LinkedHashMap<>();
        Map<UUID, Set<MatchType>> matched = new LinkedHashMap<>();
        accumulate(keyword, MatchType.KEYWORD, scores, chunks, matched);
        accumulate(semantic, MatchType.SEMANTIC, scores, chunks, matched);
        return scores.entrySet().stream()
                .map(e -> new ScoredChunk(chunks.get(e.getKey()), e.getValue()[0], matched.get(e.getKey())))
                .sorted(Comparator.comparingDouble(ScoredChunk::score).reversed())
                .toList();
    }

    private static void accumulate(List<ChunkHit> hits, MatchType type, Map<UUID, double[]> scores,
                                   Map<UUID, ChunkHit> chunks, Map<UUID, Set<MatchType>> matched) {
        for (int rank = 0; rank < hits.size(); rank++) {
            ChunkHit h = hits.get(rank);
            scores.computeIfAbsent(h.id(), k -> new double[1])[0] += 1.0 / (RRF_K + rank + 1);
            chunks.putIfAbsent(h.id(), h);
            matched.computeIfAbsent(h.id(), k -> EnumSet.noneOf(MatchType.class)).add(type);
        }
    }

    /** Tokens contain only letters and digits (diacritics removed), so they cannot inject tsquery syntax. */
    static List<String> tokens(String query) {
        if (query == null) {
            return List.of();
        }
        return Arrays.stream(TextFolding.fold(query).split("[^\\p{L}\\p{N}]+"))
                .filter(t -> !t.isBlank())
                .distinct()
                .limit(MAX_TOKENS)
                .toList();
    }

    private static List<String> prefixed(List<String> tokens) {
        return tokens.stream().map(t -> t + ":*").toList();
    }

    /** Extracts a snippet around the first matched keyword. Text is NFC, so positions after removing diacritics match the original. */
    static String snippet(String content, List<String> tokens) {
        String flat = content.replaceAll("\\s+", " ").strip();
        String folded = TextFolding.fold(flat);
        int at = -1;
        for (String t : tokens) {
            int i = folded.indexOf(t);
            if (i >= 0 && (at < 0 || i < at)) {
                at = i;
            }
        }
        if (flat.length() <= SNIPPET_CHARS) {
            return flat;
        }
        int start = Math.max(0, Math.min(at < 0 ? 0 : at - 60, flat.length() - SNIPPET_CHARS));
        int end = Math.min(flat.length(), start + SNIPPET_CHARS);
        return (start > 0 ? "…" : "") + flat.substring(start, end).strip() + (end < flat.length() ? "…" : "");
    }
}
