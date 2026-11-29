package com.aistudyguide.services.retrieval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.aistudyguide.repo.retrieval.ContentChunkStore;
import com.aistudyguide.repo.retrieval.ContentChunkStore.ChunkHit;
import com.aistudyguide.repo.retrieval.ContentChunkStore.ContentType;
import com.aistudyguide.repo.retrieval.ContentChunkStore.Source;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RetrievalUnitTest {

    @Test
    void shortTextIsOneChunkLongTextIsSplitWithOverlap() {
        assertThat(TextChunker.chunk("Câu 1: Tính 2 + 3.")).containsExactly("Câu 1: Tính 2 + 3.");
        assertThat(TextChunker.chunk("  \n ")).isEmpty();

        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= 30; i++) {
            sb.append("Câu ").append(i).append(": Đây là một câu hỏi khá dài để kiểm tra việc cắt đoạn văn bản.\n\n");
        }
        List<String> chunks = TextChunker.chunk(sb.toString());
        assertThat(chunks.size()).isGreaterThan(1);
        assertThat(chunks).allSatisfy(c -> assertThat(c.length()).isLessThanOrEqualTo(TextChunker.MAX_CHARS));
        assertThat(String.join(" ", chunks)).contains("Câu 1:").contains("Câu 30:");
    }

    @Test
    void tokensAreFoldedAndCannotInjectTsquerySyntax() {
        assertThat(SearchService.tokens("Phương trình & bậc | nhất!:*")).containsExactly("phuong", "trinh", "bac", "nhat");
        assertThat(SearchService.tokens("Đường tròn")).containsExactly("duong", "tron");
        assertThat(SearchService.tokens("   !!! ")).isEmpty();
    }

    @Test
    void reciprocalRankFusionRewardsChunksFoundByBothMethods() {
        ChunkHit a = hit("aaaaaaaa-0000-0000-0000-000000000001");
        ChunkHit b = hit("aaaaaaaa-0000-0000-0000-000000000002");
        ChunkHit c = hit("aaaaaaaa-0000-0000-0000-000000000003");
        List<SearchService.ScoredChunk> fused = SearchService.fuse(List.of(a, b), List.of(c, b));
        assertThat(fused.get(0).chunk()).isEqualTo(b);
        assertThat(fused.get(0).matchedBy()).containsExactlyInAnyOrder(SearchService.MatchType.KEYWORD,
                SearchService.MatchType.SEMANTIC);
        assertThat(fused).hasSize(3);
    }

    @Test
    void snippetCentersOnFirstMatchKeepingDiacritics() {
        String text = "Mở đầu. ".repeat(60) + "Phân tích biện pháp so sánh trong bài." + " Kết thúc.".repeat(30);
        String snippet = SearchService.snippet(text, List.of("phap"));
        assertThat(snippet).contains("biện pháp").startsWith("…");
        assertThat(snippet.length()).isLessThanOrEqualTo(SearchService.SNIPPET_CHARS + 2);
    }

    @Test
    void vectorLiteralRejectsNaN() {
        assertThat(ContentChunkStore.toLiteral(new float[]{0.5f, -1f})).isEqualTo("[0.5,-1.0]");
        assertThatThrownBy(() -> ContentChunkStore.toLiteral(new float[]{Float.NaN}))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static ChunkHit hit(String id) {
        return new ChunkHit(UUID.fromString(id), UUID.randomUUID(), null, Source.PROMPT, null, ContentType.TEXT, "x", 0.5);
    }
}
