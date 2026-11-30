package com.aistudyguide.repo.knowledge;

import com.aistudyguide.common.config.KnowledgeProperties;
import com.aistudyguide.common.lib.Taxonomy;
import jakarta.annotation.PreDestroy;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.neo4j.driver.AuthTokens;
import org.neo4j.driver.Config;
import org.neo4j.driver.Driver;
import org.neo4j.driver.GraphDatabase;
import org.neo4j.driver.Session;
import org.neo4j.driver.TransactionContext;
import org.springframework.stereotype.Repository;

/**
 * The only access to Neo4j. Every node that belongs to one document carries its id in {@code document}; authors, genres,
 * skills and concepts are shared. Labels and relationship types are constants; all values are query parameters.
 * The driver connects on first use, so the application starts without Neo4j.
 */
@Repository
public class KnowledgeGraphStore {

    private static final List<String> LABELS =
            List.of("Document", "Lesson", "Text", "Exercise", "Page", "Author", "Genre", "Skill", "Concept");

    private final KnowledgeProperties properties;
    private Driver driver;
    private boolean constraintsReady;

    public KnowledgeGraphStore(KnowledgeProperties properties) {
        this.properties = properties;
    }

    /** Replaces everything stored for this document in one transaction. */
    public void replace(GraphDocument document) {
        ensureConstraints();
        try (Session session = driver().session()) {
            session.executeWriteWithoutResult(tx -> {
                removeDocument(tx, document.id());
                write(tx, document);
                removeUnusedShared(tx);
            });
        }
    }

    public void delete(UUID documentId) {
        try (Session session = driver().session()) {
            session.executeWriteWithoutResult(tx -> {
                removeDocument(tx, documentId);
                removeUnusedShared(tx);
            });
        }
    }

    private static void removeDocument(TransactionContext tx, UUID documentId) {
        tx.run("MATCH (n) WHERE n.document = $document DETACH DELETE n", Map.of("document", documentId.toString()))
                .consume();
    }

    private static void removeUnusedShared(TransactionContext tx) {
        tx.run("MATCH (n:Author|Genre|Skill|Concept) WHERE NOT (n)--() DELETE n").consume();
    }

    private static void write(TransactionContext tx, GraphDocument document) {
        String root = document.id().toString();
        Writer writer = new Writer(tx, root);
        writer.own("Document", root, Map.of("title", document.title(), "grade", document.grade()));
        for (GraphDocument.LessonNode lesson : document.lessons()) {
            String lessonId = root + "/bai-" + lesson.number();
            writer.own("Lesson", lessonId, Map.of("number", lesson.number(), "title", lesson.title()));
            writer.link("Document", root, "HAS_LESSON", "Lesson", lessonId);
            Map<String, String> textIds = new HashMap<>();
            for (GraphDocument.TextNode text : lesson.texts()) {
                String textId = lessonId + "/text/" + key(text.title());
                textIds.put(text.key(), textId);
                writer.own("Text", textId, Map.of("title", text.title()));
                writer.link("Lesson", lessonId, "HAS_TEXT", "Text", textId);
                writer.source("Text", textId, text.quote());
                if (text.author() != null) {
                    writer.shared("Author", key(text.author()), text.author());
                    writer.link("Text", textId, "WRITTEN_BY", "Author", key(text.author()));
                }
                if (text.genre() != null) {
                    writer.shared("Genre", key(text.genre()), text.genre());
                    writer.link("Text", textId, "HAS_GENRE", "Genre", key(text.genre()));
                }
            }
            for (GraphDocument.ExerciseNode exercise : lesson.exercises()) {
                String exerciseId = lessonId + "/" + exercise.section() + "/" + exercise.number();
                writer.own("Exercise", exerciseId, Map.of("section", Taxonomy.SECTIONS.get(exercise.section()),
                        "number", exercise.number(), "quote", exercise.quote().text()));
                writer.link("Lesson", lessonId, "HAS_EXERCISE", "Exercise", exerciseId);
                writer.source("Exercise", exerciseId, exercise.quote());
                for (String text : exercise.aboutTexts()) {
                    writer.link("Exercise", exerciseId, "ABOUT", "Text", textIds.get(text));
                }
                for (String skill : exercise.skills()) {
                    writer.shared("Skill", skill, Taxonomy.SKILLS.get(skill));
                    writer.link("Exercise", exerciseId, "PRACTICES", "Skill", skill);
                }
                for (String concept : exercise.concepts()) {
                    writer.shared("Concept", key(concept), concept);
                    writer.link("Exercise", exerciseId, "MENTIONS", "Concept", key(concept));
                }
            }
        }
    }

    private record Writer(TransactionContext tx, String document) {

        void own(String label, String id, Map<String, Object> values) {
            Map<String, Object> all = new HashMap<>(values);
            all.put("document", document);
            tx.run("MERGE (n:" + label + " {id: $id}) SET n += $values", Map.of("id", id, "values", all)).consume();
        }

        void shared(String label, String id, String name) {
            tx.run("MERGE (n:" + label + " {id: $id}) ON CREATE SET n.name = $name", Map.of("id", id, "name", name))
                    .consume();
        }

        void link(String fromLabel, String from, String type, String toLabel, String to) {
            tx.run("MATCH (a:" + fromLabel + " {id: $from}), (b:" + toLabel + " {id: $to}) MERGE (a)-[:" + type
                    + "]->(b)", Map.of("from", from, "to", to)).consume();
        }

        void source(String label, String id, GraphDocument.Quote quote) {
            String pageId = document + "/p" + quote.page();
            own("Page", pageId, Map.of("pdfPage", quote.page()));
            tx.run("MATCH (a:" + label + " {id: $from}), (p:Page {id: $page}) MERGE (a)-[r:SOURCED_FROM]->(p) "
                    + "SET r.quote = $quote", Map.of("from", id, "page", pageId, "quote", quote.text())).consume();
        }
    }

    private static String key(String name) {
        return Normalizer.normalize(name, Normalizer.Form.NFC).strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    /** Counts nodes by label for one document; used by tests and checks. */
    public Map<String, Long> countNodes(UUID documentId) {
        try (Session session = driver().session()) {
            Map<String, Long> counts = new HashMap<>();
            session.run("MATCH (n) WHERE n.document = $document RETURN labels(n)[0] AS label, count(*) AS total",
                    Map.of("document", documentId.toString()))
                    .forEachRemaining(r -> counts.put(r.get("label").asString(), r.get("total").asLong()));
            return counts;
        }
    }

    /** Every string stored anywhere in the graph; used by tests to prove that something is absent. */
    public List<String> allStrings() {
        try (Session session = driver().session()) {
            List<String> values = new ArrayList<>();
            session.run("MATCH (n) UNWIND keys(n) AS k RETURN toString(n[k]) AS v "
                    + "UNION ALL MATCH ()-[r]->() UNWIND keys(r) AS k RETURN toString(r[k]) AS v")
                    .forEachRemaining(r -> values.add(r.get("v").asString()));
            return values;
        }
    }

    private synchronized void ensureConstraints() {
        if (constraintsReady) {
            return;
        }
        try (Session session = driver().session()) {
            for (String label : LABELS) {
                session.run("CREATE CONSTRAINT " + label.toLowerCase(Locale.ROOT) + "_id IF NOT EXISTS FOR (n:" + label
                        + ") REQUIRE n.id IS UNIQUE").consume();
            }
        }
        constraintsReady = true;
    }

    private synchronized Driver driver() {
        if (driver == null) {
            driver = GraphDatabase.driver(properties.neo4jUri(),
                    AuthTokens.basic(properties.neo4jUsername(), properties.neo4jPassword()),
                    Config.builder()
                            .withConnectionTimeout(5, TimeUnit.SECONDS)
                            .withMaxTransactionRetryTime(10, TimeUnit.SECONDS)
                            .build());
        }
        return driver;
    }

    @PreDestroy
    synchronized void close() {
        if (driver != null) {
            driver.close();
        }
    }
}
