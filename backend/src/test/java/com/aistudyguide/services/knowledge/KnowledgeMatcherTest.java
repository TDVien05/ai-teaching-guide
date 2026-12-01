package com.aistudyguide.services.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import com.aistudyguide.repo.knowledge.KnowledgeEntry;
import com.aistudyguide.repo.knowledge.KnowledgeEntry.RelatedText;
import com.aistudyguide.services.knowledge.KnowledgeMatch.Status;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Matching of student questions against the graph catalog. All sample content is self-written or ca dao. */
class KnowledgeMatcherTest {

    private static final RelatedText TREE = new RelatedText("Cây khế sau nhà", "Mai Lan", "Truyện ngắn");
    private static final RelatedText RAIN = new RelatedText("Mưa", null, "Thơ");
    private static final RelatedText PARENTS = new RelatedText("Công cha nghĩa mẹ", null, "Thơ lục bát");

    private static final KnowledgeEntry TREE_TEXT = text(6, 1, TREE);
    private static final KnowledgeEntry TREE_Q1 = exercise(6, 1, "Đọc", 1,
            "Kể lại các sự việc chính trong câu chuyện theo đúng trình tự", TREE);
    private static final KnowledgeEntry TREE_Q2 = exercise(6, 1, "Đọc", 2,
            "Tìm hai từ láy trong đoạn văn thứ nhất của văn bản", TREE);
    private static final KnowledgeEntry PARENTS_TEXT = text(7, 1, PARENTS);
    private static final KnowledgeEntry PARENTS_Q2 = exercise(7, 1, "Đọc", 2,
            "Cho biết thể thơ của bài ca dao và dấu hiệu giúp em nhận ra", PARENTS);
    private static final KnowledgeEntry RAIN_TEXT = text(8, 4, RAIN);

    private static final List<KnowledgeEntry> CATALOG =
            List.of(TREE_TEXT, TREE_Q1, TREE_Q2, PARENTS_TEXT, PARENTS_Q2, RAIN_TEXT);

    @Test
    void aTextTitleIsFoundWithoutDiacritics() {
        KnowledgeMatch match = find("em chua hieu van ban cay khe sau nha", null);

        assertThat(match.status()).isEqualTo(Status.MATCH);
        assertThat(match.entries()).singleElement()
                .satisfies(e -> assertThat(e.isExercise()).isFalse())
                .satisfies(e -> assertThat(e.texts().get(0).title()).isEqualTo("Cây khế sau nhà"));
    }

    @Test
    void aTitleAndAQuestionNumberPickOneExercise() {
        KnowledgeMatch match = find("Câu 2 của bài Cây khế sau nhà làm sao ạ", null);

        assertThat(match.status()).isEqualTo(Status.MATCH);
        assertThat(match.entries()).singleElement().extracting(KnowledgeEntry::quote).isEqualTo(TREE_Q2.quote());
    }

    @Test
    void aReferenceThatFitsSeveralBooksAsksForClarification() {
        KnowledgeMatch match = find("bài 1 câu 2", null);

        assertThat(match.status()).isEqualTo(Status.AMBIGUOUS);
        assertThat(match.entries()).extracting(KnowledgeEntry::grade).containsExactly(6, 7);
    }

    @Test
    void theStudentsOwnGradeBreaksATie() {
        KnowledgeMatch match = find("bài 1 câu 2", 7);

        assertThat(match.status()).isEqualTo(Status.MATCH);
        assertThat(match.entries()).singleElement().extracting(KnowledgeEntry::grade).isEqualTo(7);
    }

    @Test
    void anotherGradeIsStillFoundWhenItFitsBetter() {
        KnowledgeMatch match = find("giải thích giúp em văn bản Cây khế sau nhà", 7);

        assertThat(match.entries()).singleElement().extracting(KnowledgeEntry::grade).isEqualTo(6);
    }

    @Test
    void aBareQuestionNumberOrSmallTalkFindsNothing() {
        assertThat(find("câu 2 làm thế nào", 6).status()).isEqualTo(Status.NONE);
        assertThat(find("em chưa biết bắt đầu từ đâu", 6).status()).isEqualTo(Status.NONE);
    }

    @Test
    void aOneWordTitleOnlyCountsInQuotationMarks() {
        assertThat(find("hôm nay trời mưa nên em hỏi muộn", null).status()).isEqualTo(Status.NONE);
        assertThat(find("em hỏi về bài thơ “Mưa”", null).status()).isEqualTo(Status.MATCH);
    }

    @Test
    void aCopiedExerciseInTheAssignmentIsFound() {
        KnowledgeMatch match = KnowledgeMatcher.match(CATALOG, new KnowledgeMatcher.Query("em chưa hiểu đề",
                List.of("Tìm hai từ láy trong đoạn văn thứ nhất của văn bản."), 6));

        assertThat(match.status()).isEqualTo(Status.MATCH);
        assertThat(match.entries()).singleElement().extracting(KnowledgeEntry::number).isEqualTo(2);
    }

    @Test
    void genreAuthorAndConceptAreHiddenUnlessTheStudentSaidThem() {
        KnowledgeEntry hidden = find("Cho biết thể thơ của bài ca dao Công cha nghĩa mẹ", 7).entries().get(0);
        assertThat(hidden.texts().get(0).genre()).isNull();
        assertThat(hidden.concepts()).isEmpty();

        KnowledgeEntry told = find("Công cha nghĩa mẹ có phải thơ lục bát không, câu 2 hỏi về từ láy", 7)
                .entries().get(0);
        assertThat(told.texts().get(0).genre()).isEqualTo("Thơ lục bát");
        assertThat(told.concepts()).containsExactly("từ láy");

        assertThat(find("văn bản Cây khế sau nhà", 6).entries().get(0).texts().get(0).author()).isNull();
    }

    @Test
    void aLessonTitleThatNamesAGenreIsHiddenUntilTheStudentSaysIt() {
        List<KnowledgeEntry> catalog = List.of(new KnowledgeEntry(7, 2, "Thơ lục bát quê hương", "Đọc", 1,
                "Cho biết thể thơ của bài ca dao", List.of(), List.of(), List.of()));

        assertThat(KnowledgeMatcher.match(catalog, new KnowledgeMatcher.Query("bài 2 câu 1", List.of(), 7))
                .entries()).singleElement().extracting(KnowledgeEntry::lessonTitle).isEqualTo("");
        assertThat(KnowledgeMatcher.match(catalog,
                new KnowledgeMatcher.Query("bài 2 câu 1 về thơ lục bát phải không", List.of(), 7)).entries())
                .singleElement().extracting(KnowledgeEntry::lessonTitle).isEqualTo("Thơ lục bát quê hương");
    }

    @Test
    void candidatesAreLimited() {
        List<KnowledgeEntry> many = IntStream.rangeClosed(1, 12)
                .mapToObj(n -> exercise(6, 1, "Đọc", 3, "Câu hỏi số " + n + " về nhân vật trong truyện", TREE))
                .toList();

        assertThat(KnowledgeMatcher.match(many, new KnowledgeMatcher.Query("bài 1 câu 3", List.of(), 6)).entries())
                .hasSize(KnowledgeMatcher.MAX_CANDIDATES);
    }

    private static KnowledgeMatch find(String message, Integer grade) {
        return KnowledgeMatcher.match(CATALOG, new KnowledgeMatcher.Query(message, List.of(), grade));
    }

    private static KnowledgeEntry text(int grade, int lesson, RelatedText related) {
        return new KnowledgeEntry(grade, lesson, "Bài học " + lesson, null, null, null, List.of(related), List.of(),
                List.of());
    }

    private static KnowledgeEntry exercise(int grade, int lesson, String section, int number, String quote,
                                           RelatedText related) {
        return new KnowledgeEntry(grade, lesson, "Bài học " + lesson, section, number, quote, List.of(related),
                List.of("Phân tích cốt truyện, trình tự sự việc"), List.of("từ láy"));
    }
}
