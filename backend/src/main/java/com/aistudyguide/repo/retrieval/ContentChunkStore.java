package com.aistudyguide.repo.retrieval;

import com.aistudyguide.entity.attachment.AttachmentPage;
import com.aistudyguide.services.retrieval.TextChunker;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The {@code content_chunks} table: content passages for retrieval. Accessed via JDBC (not mapped with JPA) because of
 * the {@code vector} and {@code tsvector} columns. Every read query filters by {@code user_id} (ownership).
 */
@Repository
public class ContentChunkStore {

    private static final Logger log = LoggerFactory.getLogger(ContentChunkStore.class);
    /** pgvector's HNSW limit for the vector type. Above it, search is exact (scans the user's rows). */
    static final int HNSW_MAX_DIMENSIONS = 2000;

    public enum Source { PROMPT, ATTACHMENT }

    public enum ContentType { TEXT, FIGURE }

    public record PendingChunk(UUID id, String content) {
    }

    public record ChunkHit(UUID id, UUID assignmentId, UUID attachmentId, Source source, Integer pageNumber,
                           ContentType contentType, String content, double score) {
    }

    private final JdbcClient jdbc;
    private final TransactionTemplate tx;
    private final Set<Integer> indexedDimensions = ConcurrentHashMap.newKeySet();

    public ContentChunkStore(JdbcClient jdbc, TransactionTemplate tx) {
        this.jdbc = jdbc;
        this.tx = tx;
    }

    /** Replaces all chunks of a file with the new page content (text + figure descriptions). Call inside a transaction. */
    public int replaceAttachmentChunks(UUID userId, UUID assignmentId, UUID attachmentId, List<AttachmentPage> pages) {
        jdbc.sql("delete from content_chunks where attachment_id = ?").param(attachmentId).update();
        int count = 0;
        for (AttachmentPage page : pages) {
            int index = 0;
            for (String piece : TextChunker.chunk(page.getText())) {
                insert(userId, assignmentId, attachmentId, Source.ATTACHMENT, page.getPageNumber(), index++,
                        ContentType.TEXT, piece);
                count++;
            }
            if (page.getFigureDescription() != null) {
                for (String piece : TextChunker.chunk(page.getFigureDescription())) {
                    insert(userId, assignmentId, attachmentId, Source.ATTACHMENT, page.getPageNumber(), index++,
                            ContentType.FIGURE, piece);
                    count++;
                }
            }
        }
        return count;
    }

    /** Indexes the assignment's confirmed prompt (with its title). Call inside a transaction. */
    public int replacePromptChunks(UUID userId, UUID assignmentId, String title, String confirmedText) {
        jdbc.sql("delete from content_chunks where assignment_id = ? and source = 'PROMPT'").param(assignmentId).update();
        int index = 0;
        String body = (title == null ? "" : title + "\n\n") + (confirmedText == null ? "" : confirmedText);
        for (String piece : TextChunker.chunk(body)) {
            insert(userId, assignmentId, null, Source.PROMPT, null, index++, ContentType.TEXT, piece);
        }
        return index;
    }

    private void insert(UUID userId, UUID assignmentId, UUID attachmentId, Source source, Integer page, int index,
                        ContentType type, String content) {
        jdbc.sql("""
                        insert into content_chunks (user_id, assignment_id, attachment_id, source, page_number,
                                                    chunk_index, content_type, content, char_count)
                        values (:userId, :assignmentId, :attachmentId, :source, :page, :index, :type, :content, :chars)""")
                .param("userId", userId)
                .param("assignmentId", assignmentId)
                .param("attachmentId", attachmentId, java.sql.Types.OTHER)
                .param("source", source.name())
                .param("page", page, java.sql.Types.INTEGER)
                .param("index", index)
                .param("type", type.name())
                .param("content", content)
                .param("chars", content.length())
                .update();
    }

    /** Chunks with no embedding or with one from an old model (changing the model re-embeds automatically). */
    public List<PendingChunk> findNeedingEmbedding(String model, int limit) {
        return jdbc.sql("""
                        select id, content from content_chunks
                        where embedding is null or embedding_model <> :model
                        order by created_at limit :limit""")
                .param("model", model)
                .param("limit", limit)
                .query((rs, i) -> new PendingChunk(rs.getObject("id", UUID.class), rs.getString("content")))
                .list();
    }

    public long countNeedingEmbedding(String model) {
        return jdbc.sql("select count(*) from content_chunks where embedding is null or embedding_model <> :model")
                .param("model", model).query(Long.class).single();
    }

    public void saveEmbedding(UUID chunkId, float[] vector, String model) {
        jdbc.sql("""
                        update content_chunks set embedding = cast(:v as vector), embedding_model = :model,
                               embedding_dimensions = :dims, embedded_at = now()
                        where id = :id""")
                .param("v", toLiteral(vector))
                .param("model", model)
                .param("dims", vector.length)
                .param("id", chunkId)
                .update();
    }

    /**
     * Creates an HNSW (cosine) index for the current model's dimensions. The {@code embedding} column has no fixed
     * dimension, so this is an expression index plus a partial index on {@code embedding_dimensions}.
     */
    public void ensureVectorIndex(int dimensions) {
        if (dimensions <= 0 || indexedDimensions.contains(dimensions)) {
            return;
        }
        if (dimensions > HNSW_MAX_DIMENSIONS) {
            log.warn("Embedding has {} dimensions (> {}): no HNSW index, using exact search", dimensions,
                    HNSW_MAX_DIMENSIONS);
            indexedDimensions.add(dimensions);
            return;
        }
        // dimensions is an integer controlled by code -> safe to concatenate into DDL.
        jdbc.sql("create index if not exists ix_content_chunks_embedding_d" + dimensions
                + " on content_chunks using hnsw ((embedding::vector(" + dimensions + ")) vector_cosine_ops)"
                + " where embedding_dimensions = " + dimensions).update();
        indexedDimensions.add(dimensions);
    }

    /** Accent-insensitive full-text (keyword) search. {@code tsQuery} only contains sanitized alphanumeric tokens. */
    public List<ChunkHit> keywordSearch(UUID userId, UUID assignmentId, String tsQuery, int limit) {
        String sql = """
                select c.id, c.assignment_id, c.attachment_id, c.source, c.page_number, c.content_type, c.content,
                       ts_rank_cd(c.search_vector, q) as score
                from content_chunks c, to_tsquery('simple', f_unaccent(:tsq)) q
                where c.user_id = :userId and c.search_vector @@ q
                """ + (assignmentId != null ? " and c.assignment_id = :assignmentId" : "") + """

                order by score desc limit :limit""";
        JdbcClient.StatementSpec spec = jdbc.sql(sql).param("tsq", tsQuery).param("userId", userId).param("limit", limit);
        if (assignmentId != null) {
            spec = spec.param("assignmentId", assignmentId);
        }
        return spec.query((rs, i) -> hit(rs)).list();
    }

    /** Searches by cosine similarity over embeddings of the current model. */
    public List<ChunkHit> vectorSearch(UUID userId, UUID assignmentId, float[] query, String model, int limit) {
        int d = query.length;
        String cast = "(c.embedding::vector(" + d + "))";
        String sql = "select c.id, c.assignment_id, c.attachment_id, c.source, c.page_number, c.content_type, c.content,"
                + " 1 - (" + cast + " <=> cast(:v as vector(" + d + "))) as score"
                + " from content_chunks c"
                + " where c.user_id = :userId and c.embedding_model = :model and c.embedding_dimensions = " + d
                + (assignmentId != null ? " and c.assignment_id = :assignmentId" : "")
                + " order by " + cast + " <=> cast(:v as vector(" + d + ")) limit :limit";
        return tx.execute(status -> {
            // pgvector >= 0.8: keep scanning the index when the user_id filter removes results.
            jdbc.sql("set local hnsw.iterative_scan = strict_order").update();
            JdbcClient.StatementSpec spec = jdbc.sql(sql).param("v", toLiteral(query)).param("userId", userId)
                    .param("model", model).param("limit", limit);
            if (assignmentId != null) {
                spec = spec.param("assignmentId", assignmentId);
            }
            return spec.query((rs, i) -> hit(rs)).list();
        });
    }

    public record ChunkStats(long total, long embedded) {
    }

    public ChunkStats statsForAttachment(UUID attachmentId) {
        return jdbc.sql("select count(*) as total, count(embedding) as embedded from content_chunks where attachment_id = ?")
                .param(attachmentId)
                .query((rs, i) -> new ChunkStats(rs.getLong("total"), rs.getLong("embedded")))
                .single();
    }

    private static ChunkHit hit(java.sql.ResultSet rs) throws java.sql.SQLException {
        int page = rs.getInt("page_number");
        Integer pageNumber = rs.wasNull() ? null : page;
        return new ChunkHit(rs.getObject("id", UUID.class), rs.getObject("assignment_id", UUID.class),
                rs.getObject("attachment_id", UUID.class), Source.valueOf(rs.getString("source")), pageNumber,
                ContentType.valueOf(rs.getString("content_type")), rs.getString("content"), rs.getDouble("score"));
    }

    public static String toLiteral(float[] vector) {
        StringBuilder sb = new StringBuilder(vector.length * 10).append('[');
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            float v = vector[i];
            if (Float.isNaN(v) || Float.isInfinite(v)) {
                throw new IllegalArgumentException("invalid embedding value");
            }
            sb.append(v);
        }
        return sb.append(']').toString();
    }
}
