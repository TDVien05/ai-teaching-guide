package com.aistudyguide.retrieval;

import com.aistudyguide.common.ApiException;
import com.aistudyguide.common.TextFolding;
import com.aistudyguide.retrieval.ContentChunkStore.ChunkHit;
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
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * Tìm kiếm hybrid trên nội dung của CHÍNH học sinh: full-text (không phân biệt dấu) + vector (pgvector),
 * gộp bằng Reciprocal Rank Fusion. Không có embedding thì tự hạ cấp về keyword.
 */
@Service
public class SearchService {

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
    private final JdbcClient jdbc;

    public SearchService(ContentChunkStore store, EmbeddingService embeddings, JdbcClient jdbc) {
        this.store = store;
        this.embeddings = embeddings;
        this.jdbc = jdbc;
    }

    public SearchResponse search(UUID userId, String query, int limit) {
        List<String> tokens = tokens(query);
        if (tokens.isEmpty()) {
            throw ApiException.badRequest("QUERY_REQUIRED", "Em hãy nhập từ khoá cần tìm.");
        }
        HybridResult result = hybrid(userId, null, query, tokens, CANDIDATES);

        // Mỗi bài tập chỉ hiện đoạn khớp tốt nhất.
        Map<UUID, ScoredChunk> best = new LinkedHashMap<>();
        for (ScoredChunk sc : result.ranked()) {
            best.putIfAbsent(sc.chunk().assignmentId(), sc);
        }
        List<ScoredChunk> top = best.values().stream().limit(Math.max(1, Math.min(limit, 20))).toList();
        Map<UUID, AssignmentMeta> meta = loadMeta(userId, top.stream().map(s -> s.chunk().assignmentId()).toList());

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
     * Truy hồi ngữ cảnh trong MỘT bài tập (dùng cho tạo roadmap/hướng dẫn ở Phase 2–3):
     * đoạn đề, nội dung trang và mô tả hình liên quan nhất tới {@code query}.
     */
    public List<ScoredChunk> retrieveContext(UUID userId, UUID assignmentId, String query, int k) {
        List<String> tokens = tokens(query);
        if (tokens.isEmpty()) {
            return List.of();
        }
        return hybrid(userId, assignmentId, query, tokens, Math.max(k * 3, 10)).ranked().stream().limit(k).toList();
    }

    private record HybridResult(List<ScoredChunk> ranked, Mode mode) {
    }

    private HybridResult hybrid(UUID userId, UUID assignmentId, String query, List<String> tokens, int candidates) {
        List<ChunkHit> keyword = store.keywordSearch(userId, assignmentId, String.join(" & ", prefixed(tokens)), candidates);
        if (keyword.isEmpty() && tokens.size() > 1) {
            keyword = store.keywordSearch(userId, assignmentId, String.join(" | ", prefixed(tokens)), candidates);
        }
        List<ChunkHit> semantic = List.of();
        Mode mode = Mode.KEYWORD_ONLY;
        Optional<float[]> vector = embeddings.embedQuery(userId, query);
        if (vector.isPresent()) {
            mode = Mode.HYBRID;
            semantic = store.vectorSearch(userId, assignmentId, vector.get(), embeddings.model(), candidates).stream()
                    .filter(h -> h.score() >= MIN_SIMILARITY)
                    .toList();
        }
        return new HybridResult(fuse(keyword, semantic), mode);
    }

    /** Reciprocal Rank Fusion: score = Σ 1 / (k + rank). Ổn định khi hai thang điểm khác nhau. */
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

    /** Token chỉ gồm chữ/số (đã bỏ dấu) nên không thể chèn cú pháp tsquery. */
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

    /** Trích đoạn quanh từ khoá đầu tiên tìm thấy. Văn bản đã NFC nên vị trí sau khi bỏ dấu khớp vị trí gốc. */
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

    private record AssignmentMeta(String title, String subject, Integer grade, String status, Instant updatedAt) {
    }

    private Map<UUID, AssignmentMeta> loadMeta(UUID userId, List<UUID> ids) {
        Map<UUID, AssignmentMeta> out = new LinkedHashMap<>();
        if (ids.isEmpty()) {
            return out;
        }
        jdbc.sql("select id, title, subject, grade, status, updated_at from assignments where user_id = :userId and id in (:ids)")
                .param("userId", userId)
                .param("ids", ids)
                .query(rs -> {
                    out.put(rs.getObject("id", UUID.class), new AssignmentMeta(rs.getString("title"),
                            rs.getString("subject"), rs.getInt("grade"), rs.getString("status"),
                            rs.getTimestamp("updated_at").toInstant()));
                });
        return out;
    }
}
