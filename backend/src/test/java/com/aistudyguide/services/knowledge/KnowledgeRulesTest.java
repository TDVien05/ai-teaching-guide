package com.aistudyguide.services.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/** The rules that keep answers and invented content out of the graph. Sample content is self-written. */
class KnowledgeRulesTest {

    private static final SortedMap<Integer, String> BOOK = new TreeMap<>(Map.of(
            1, "MỤC LỤC\nBài 1. Khu vườn nhỏ ........ 3",
            2, "# BÀI 1: KHU VƯỜN NHỎ\n## BÀI TẬP\n### I. ĐỌC\n#### CÂY KHẾ SAU NHÀ\nSau nhà em có một cây khế.",
            3, "**1.** Tìm hai *từ láy* trong văn bản.\n## HƯỚNG DẪN LÀM BÀI TẬP\n1. Đáp án mẫu.",
            4, "Phần tiếp theo của đáp án."));

    private static JsonNode json(String value) throws Exception {
        return new ObjectMapper().readTree(value);
    }

    private static SortedMap<Integer, String> lessonPages() {
        return ExerciseSections.lessons(BOOK).get(1).pages();
    }

    @Test
    void answerGuidesAndTextBeforeALessonAreDropped() {
        var lessons = ExerciseSections.lessons(BOOK);
        assertThat(lessons.keySet()).containsExactly(1);
        assertThat(lessons.get(1).title()).isEqualTo("KHU VƯỜN NHỎ");
        assertThat(lessons.get(1).pages().keySet()).containsExactly(2, 3);
        assertThat(String.join("", lessons.get(1).pages().values()))
                .doesNotContain("Đáp án", "đáp án", "MỤC LỤC");
    }

    @Test
    void guideHeadingsWithoutMarkersAndPageGapsCloseTheLesson() {
        for (String heading : List.of("HƯỚNG DẪN LÀM BÀI TẬP", "Hướng dẫn làm bài tập", "**Hướng dẫn giải bài tập**")) {
            var lessons = ExerciseSections.lessons(new TreeMap<>(Map.of(1, "# BÀI 1: A\nCâu hỏi\n" + heading + "\nĐáp án")));
            assertThat(lessons.get(1).pages().get(1)).as(heading).doesNotContain("Đáp án");
        }
        var gap = ExerciseSections.lessons(new TreeMap<>(Map.of(1, "# BÀI 1: A\nCâu hỏi", 3, "Đáp án")));
        assertThat(gap.get(1).pages().keySet()).containsExactly(1);
    }

    @Test
    void onlyContentSupportedByThePagesIsKept() throws Exception {
        var result = ExtractionValidator.validate(json("""
                {"texts":[{"key":"t1","title":"Cây khế sau nhà","author":"Người Lạ","genre":"Bịa","page":2,
                           "quote":"Sau nhà em có một cây khế."},
                          {"key":"t2","title":"Văn bản không có","page":2,"quote":"Sau nhà em có một cây khế."}],
                 "exercises":[
                  {"section":"DOC","number":1,"page":3,"quote":"Tìm hai từ láy trong văn bản.",
                   "skills":["WORD_STRUCTURE","INVENTED"],"about_texts":["t1","t9"],"concepts":["từ láy","ẩn dụ"]},
                  {"section":"DOC","number":2,"page":3,"quote":"Đáp án mẫu.","skills":[]},
                  {"section":"KHAC","number":3,"page":3,"quote":"Tìm hai từ láy trong văn bản."}]}
                """), lessonPages());

        assertThat(result.texts()).singleElement().satisfies(t -> {
            assertThat(t.author()).isNull();
            assertThat(t.genre()).isNull();
        });
        assertThat(result.exercises()).singleElement().satisfies(e -> {
            assertThat(e.skills()).containsExactly("WORD_STRUCTURE");
            assertThat(e.aboutTexts()).containsExactly("t1");
            assertThat(e.concepts()).containsExactly("từ láy");
        });
        assertThat(result.dropped()).isEqualTo(8);
    }

    @Test
    void wrongPageNumbersAreCorrectedSubQuestionsMergedAndMissingNumbersDefaulted() throws Exception {
        var result = ExtractionValidator.validate(json("""
                {"texts":[],"exercises":[
                  {"section":"DOC","number":"","page":"2","quote":"Tìm hai từ láy trong văn bản.","skills":["PLOT"]},
                  {"section":"DOC","number":1,"page":3,"quote":"trong văn bản.","skills":["THEME"]}]}
                """), lessonPages());

        assertThat(result.exercises()).singleElement().satisfies(e -> {
            assertThat(e.number()).isEqualTo(1);
            assertThat(e.quote().page()).isEqualTo(3);
            assertThat(e.skills()).containsExactly("PLOT", "THEME");
        });
    }

    @Test
    void longQuotesAreShortenedToARealBeginning() throws Exception {
        String sentence = "Viết một đoạn văn " + "về cây khế ".repeat(40);
        var result = ExtractionValidator.validate(
                json("{\"exercises\":[{\"section\":\"VIET\",\"number\":1,\"page\":1,\"quote\":\"" + sentence + "\"}]}"),
                new TreeMap<>(Map.of(1, sentence)));
        assertThat(result.exercises().get(0).quote().text()).hasSizeLessThanOrEqualTo(240);
        assertThat(sentence).startsWith(result.exercises().get(0).quote().text());
    }
}
