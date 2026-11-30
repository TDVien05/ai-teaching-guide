package com.aistudyguide.repo.knowledge;

import java.util.List;
import java.util.UUID;

/** The verified content of one document, ready to be written to the graph. */
public record GraphDocument(UUID id, String title, int grade, List<LessonNode> lessons) {

    /** A verbatim quote and the PDF page it is on. */
    public record Quote(int page, String text) {
    }

    /** @param key links exercises of the same lesson to this text */
    public record TextNode(String key, String title, String author, String genre, Quote quote) {
    }

    public record ExerciseNode(String section, int number, Quote quote, List<String> skills, List<String> aboutTexts,
                               List<String> concepts) {
    }

    public record LessonNode(int number, String title, List<TextNode> texts, List<ExerciseNode> exercises) {
    }
}
