package com.aistudyguide.repo.knowledge;

import com.aistudyguide.common.config.KnowledgeProperties;
import com.aistudyguide.common.lib.Taxonomy;
import jakarta.annotation.PreDestroy;
import java.text.Normalizer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.neo4j.driver.AuthTokens;
import org.neo4j.driver.Config;
import org.neo4j.driver.Driver;
import org.neo4j.driver.GraphDatabase;
import org.neo4j.driver.Session;
import org.neo4j.driver.TransactionConfig;
import org.neo4j.driver.TransactionContext;
import org.neo4j.driver.Value;
import org.neo4j.driver.exceptions.Neo4jException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Repository;

/**
 * The only access to Neo4j. Every node that belongs to one document carries its id in {@code document}; authors, genres,
 * skills and concepts are shared. Labels and relationship types are constants; all values are query parameters.
 * The driver connects on first use, so the application starts without Neo4j.
 */
@Repository
public class KnowledgeGraphStore {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeGraphStore.class);

    private static final List<String> LABELS =
            List.of("Document", "Lesson", "Text", "Exercise", "Page", "Author", "Genre", "Skill", "Concept");

    private static final Duration READ_TIMEOUT = Duration.ofSeconds(2);

    private static final String TEXT_MAP = "{title: t.title, "
            + "author: head([(t)-[:WRITTEN_BY]->(a:Author) | a.name]), "
            + "genre: head([(t)-[:HAS_GENRE]->(g:Genre) | g.name])}";

    private static final String EXERCISES = "MATCH (d:Document)-[:HAS_LESSON]->(l:Lesson)-[:HAS_EXERCISE]->(e:Exercise) "
            + "RETURN d.grade AS grade, l.number AS lesson, l.title AS lessonTitle, e.section AS section, "
            + "e.number AS number, e.quote AS quote, [(e)-[:ABOUT]->(t:Text) | " + TEXT_MAP + "] AS texts, "
            + "[(e)-[:PRACTICES]->(s:Skill) | s.name] AS skills, [(e)-[:MENTIONS]->(c:Concept) | c.name] AS concepts "
            + "ORDER BY grade, lesson, section, number";

    private static final String TEXTS = "MATCH (d:Document)-[:HAS_LESSON]->(l:Lesson)-[:HAS_TEXT]->(t:Text) "
            + "RETURN d.grade AS grade, l.number AS lesson, l.title AS lessonTitle, [" + TEXT_MAP + "] AS texts "
            + "ORDER BY grade, lesson, t.title";

    private final KnowledgeProperties properties;
    private Driver driver;
    private boolean constraintsReady;

    public KnowledgeGraphStore(KnowledgeProperties properties) {
        this.properties = properties;
    }

    /** Replaces everything stored for this document in one transaction. */
    public void replace(GraphDocument document) {
        String detail = "documentId=" + document.id() + " lessons=" + document.lessons().size()
                + " texts=" + document.lessons().stream().mapToInt(l -> l.texts().size()).sum()
                + " exercises=" + document.lessons().stream().mapToInt(l -> l.exercises().size()).sum();
        timed("replace", detail, () -> {
            ensureConstraints();
            try (Session session = driver().session()) {
                session.executeWriteWithoutResult(tx -> {
                    removeDocument(tx, document.id());
                    write(tx, document);
                    removeUnusedShared(tx);
                });
            }
            return "ok";
        });
    }

    public void delete(UUID documentId) {
        timed("delete", "documentId=" + documentId, () -> {
            try (Session session = driver().session()) {
                session.executeWriteWithoutResult(tx -> {
                    removeDocument(tx, documentId);
                    removeUnusedShared(tx);
                });
            }
            return "ok";
        });
    }

    /** Logs one call to Neo4j. Error messages are left out: they can repeat query parameters, which hold book text. */
    private static <T> T timed(String operation, String detail, Supplier<T> call) {
        log.info("Neo4j call: operation={} {}", operation, detail);
        long started = System.nanoTime();
        try {
            T result = call.get();
            log.info("Neo4j result: operation={} status=ok durationMs={}{}", operation,
                    (System.nanoTime() - started) / 1_000_000,
                    result instanceof List<?> list ? " rows=" + list.size() : "");
            return result;
        } catch (RuntimeException e) {
            log.warn("Neo4j failed: operation={} durationMs={} error={} code={}", operation,
                    (System.nanoTime() - started) / 1_000_000, e.getClass().getSimpleName(),
                    e instanceof Neo4jException neo4j ? neo4j.code() : "none");
            throw e;
        }
    }

    /**
     * Every exercise and text in the graph, for matching in the application: no student text is sent to Neo4j. Document
     * titles (free text typed by an admin) and the quotes of reading texts are not read.
     */
    public List<KnowledgeEntry> readCatalog() {
        return timed("readCatalog", "timeoutMs=" + READ_TIMEOUT.toMillis(), this::queryCatalog);
    }

    private List<KnowledgeEntry> queryCatalog() {
        TransactionConfig config = TransactionConfig.builder().withTimeout(READ_TIMEOUT).build();
        try (Session session = driver().session()) {
            List<KnowledgeEntry> entries = new ArrayList<>();
            session.run(EXERCISES, Map.of(), config).forEachRemaining(r -> entries.add(new KnowledgeEntry(
                    r.get("grade").asInt(), r.get("lesson").asInt(), r.get("lessonTitle").asString(""),
                    r.get("section").asString(), r.get("number").asInt(), r.get("quote").asString(),
                    r.get("texts").asList(KnowledgeGraphStore::relatedText),
                    r.get("skills").asList(Value::asString), r.get("concepts").asList(Value::asString))));
            session.run(TEXTS, Map.of(), config).forEachRemaining(r -> entries.add(new KnowledgeEntry(
                    r.get("grade").asInt(), r.get("lesson").asInt(), r.get("lessonTitle").asString(""),
                    null, null, null, r.get("texts").asList(KnowledgeGraphStore::relatedText),
                    List.of(), List.of())));
            // The same book uploaded twice must not make every reference ambiguous.
            return entries.stream().distinct().toList();
        }
    }

    private static KnowledgeEntry.RelatedText relatedText(Value value) {
        return new KnowledgeEntry.RelatedText(value.get("title").asString(),
                value.get("author").asString(null), value.get("genre").asString(null));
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
                            // The default (60s) would stall a chat reply when Neo4j is down.
                            .withConnectionAcquisitionTimeout(6, TimeUnit.SECONDS)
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
