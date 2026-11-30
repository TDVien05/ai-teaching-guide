"""Step 3: load the verified extraction into Neo4j. Loading the same book again replaces it."""

import json

from neo4j import GraphDatabase

from .common import DATA_DIR, TOOL_DIR, normalize, read_env
from .taxonomy import SECTIONS, SKILLS

BOOK = {"id": "bt-ngu-van-6-tap-1", "title": "Bài tập Ngữ văn 6, tập một"}
LABELS = ["Book", "Lesson", "Text", "Exercise", "Page", "Author", "Genre", "Skill", "Concept"]


def build_rows(extraction, book=BOOK):
    """Turns the extraction into node and relationship rows with deterministic ids."""
    nodes = {label: {} for label in LABELS}
    edges = set()
    quotes = []

    def node(label, node_id, **properties):
        nodes[label].setdefault(node_id, {"id": node_id, **properties})
        return label, node_id

    def link(start, kind, end):
        edges.add((start[0], start[1], kind, end[0], end[1]))

    def sourced(item_node, number, quote):
        page = node("Page", f"{book['id']}/p{number}", book=book["id"], pdf_page=number)
        quotes.append((item_node, page, quote))

    root = node("Book", book["id"], book=book["id"], title=book["title"])
    for lesson in extraction["lessons"]:
        lesson_id = f"{book['id']}/bai-{lesson['number']}"
        lesson_node = node("Lesson", lesson_id, book=book["id"], number=lesson["number"], title=lesson["title"])
        link(root, "HAS_LESSON", lesson_node)
        by_key = {}
        for text in lesson["texts"]:
            text_node = node("Text", f"{lesson_id}/text/{normalize(text['title'])}", book=book["id"],
                             title=text["title"])
            by_key[text["key"]] = text_node
            link(lesson_node, "HAS_TEXT", text_node)
            sourced(text_node, text["page"], text["quote"])
            if text["author"]:
                link(text_node, "WRITTEN_BY", node("Author", normalize(text["author"]), name=text["author"]))
            if text["genre"]:
                link(text_node, "HAS_GENRE", node("Genre", normalize(text["genre"]), name=text["genre"]))
        for item in lesson["exercises"]:
            exercise = node("Exercise", f"{lesson_id}/{item['section']}/{item['number']}", book=book["id"],
                            section=SECTIONS[item["section"]], number=item["number"], quote=item["quote"])
            link(lesson_node, "HAS_EXERCISE", exercise)
            sourced(exercise, item["page"], item["quote"])
            for key in item["about_texts"]:
                link(exercise, "ABOUT", by_key[key])
            for code in item["skills"]:
                link(exercise, "PRACTICES", node("Skill", code, name=SKILLS[code]))
            for concept in item["concepts"]:
                link(exercise, "MENTIONS", node("Concept", normalize(concept), name=concept))
    return nodes, sorted(edges), quotes


def connect():
    env = read_env(TOOL_DIR / ".env")
    if not env.get("NEO4J_PASSWORD"):
        raise SystemExit(f"Set NEO4J_PASSWORD in {TOOL_DIR / '.env'}")
    driver = GraphDatabase.driver(env.get("NEO4J_URI") or "bolt://127.0.0.1:7687",
                                  auth=("neo4j", env["NEO4J_PASSWORD"]))
    driver.verify_connectivity()
    return driver


def write_graph(tx, book_id, nodes, edges, quotes):
    # Labels and relationship types come from the constants above, never from model output. Values are parameters.
    tx.run("MATCH (n) WHERE n.book = $book DETACH DELETE n", book=book_id)
    for label, rows in nodes.items():
        tx.run(f"UNWIND $rows AS row MERGE (n:{label} {{id: row.id}}) SET n += row", rows=list(rows.values()))
    for start_label, start, kind, end_label, end in edges:
        tx.run(f"MATCH (a:{start_label} {{id: $start}}), (b:{end_label} {{id: $end}}) MERGE (a)-[:{kind}]->(b)",
               start=start, end=end)
    for (label, node_id), (_, page_id), quote in quotes:
        tx.run(f"MATCH (a:{label} {{id: $start}}), (p:Page {{id: $page}}) "
               "MERGE (a)-[r:SOURCED_FROM]->(p) SET r.quote = $quote", start=node_id, page=page_id, quote=quote)
    # Shared nodes (author, genre, skill, concept) that no longer have any link.
    tx.run("MATCH (n:Author|Genre|Skill|Concept) WHERE NOT (n)--() DELETE n")


def counts(driver):
    nodes, _, _ = driver.execute_query("MATCH (n) RETURN labels(n)[0] AS name, count(*) AS total ORDER BY name")
    links, _, _ = driver.execute_query("MATCH ()-[r]->() RETURN type(r) AS name, count(*) AS total ORDER BY name")
    return {r["name"]: r["total"] for r in nodes}, {r["name"]: r["total"] for r in links}


def run(path=DATA_DIR / "extraction.json", book=BOOK):
    extraction = json.loads(path.read_text(encoding="utf-8"))
    nodes, edges, quotes = build_rows(extraction, book)
    with connect() as driver:
        for label in LABELS:
            driver.execute_query(
                f"CREATE CONSTRAINT {label.lower()}_id IF NOT EXISTS FOR (n:{label}) REQUIRE n.id IS UNIQUE")
        with driver.session() as session:
            session.execute_write(write_graph, book["id"], nodes, edges, quotes)
        node_counts, link_counts = counts(driver)
    print(f"nodes: {node_counts}")
    print(f"relationships: {link_counts}")
