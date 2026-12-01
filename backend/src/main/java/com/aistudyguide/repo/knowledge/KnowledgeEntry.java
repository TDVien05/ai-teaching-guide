package com.aistudyguide.repo.knowledge;

import java.util.List;

/**
 * One thing in the knowledge graph that tutor chat can refer to: an exercise, or (when {@code section} is {@code null})
 * a reading text or a whole lesson.
 *
 * @param quote the verbatim beginning of the exercise question; {@code null} for texts and lessons
 */
public record KnowledgeEntry(int grade, int lesson, String lessonTitle, String section, Integer number, String quote,
                             List<RelatedText> texts, List<String> skills, List<String> concepts) {

    public record RelatedText(String title, String author, String genre) {
    }

    public boolean isExercise() {
        return section != null;
    }
}
