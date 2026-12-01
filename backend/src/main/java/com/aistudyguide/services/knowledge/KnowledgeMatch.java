package com.aistudyguide.services.knowledge;

import com.aistudyguide.repo.knowledge.KnowledgeEntry;
import java.util.List;

/**
 * What the graph knows about a student's question.
 *
 * @param entries already redacted: safe to put into a tutor prompt
 */
public record KnowledgeMatch(Status status, List<KnowledgeEntry> entries) {

    public enum Status {
        /** One item clearly fits. */
        MATCH,
        /** Several items fit equally well: the tutor should ask which one the student means. */
        AMBIGUOUS,
        NONE
    }

    public static final KnowledgeMatch NONE = new KnowledgeMatch(Status.NONE, List.of());
}
