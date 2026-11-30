# Literature knowledge graph (standalone)

An offline tool that turns a scanned Literature workbook into a Neo4j graph. Students never upload to it.

> Since 2026-11-30 the application builds the graph itself when an admin uploads a document (see the root README).
> This tool is kept for experiments. Its `compose.yaml` uses the same ports as the application's Neo4j, so run only
> one of them, or load into the application's Neo4j by using the same `NEO4J_PASSWORD` here without starting this one.
> Note that its `load` command writes a separate graph with `Book` nodes next to the application's `Document` nodes.

```text
PDF -> transcribe (vision) -> extract (per lesson) -> verify -> Neo4j
```

## Copyright and privacy

Use only books you have permission to process. Transcribing sends page images to the AI provider, and extraction sends
page text. The tool reads `OPENROUTER_API_KEY`, `OPENROUTER_MODEL`, `OPENROUTER_BASE_URL` and
`LLM_PROVIDER_DATA_COLLECTION` (default `deny`) from the repository `.env`.

Never commit the PDF, `data/` (page images, transcriptions, extraction) or `.env`. Graph nodes contain quotes from the
book, so do not share database exports either.

## Setup

Run from this folder (Git Bash on Windows; on Linux/macOS use `.venv/bin/python`). Copy `.env.example` to `.env` and set
`NEO4J_PASSWORD`. Neo4j uses the password only when its volume is first created.

```bash
python -m venv .venv
.venv/Scripts/python -m pip install -r requirements.txt
docker compose up -d --wait
```

## Run

Page numbers are PDF page numbers, not the printed ones.

```bash
.venv/Scripts/python -m kg transcribe --pdf /path/to/book.pdf --pages 4-9   # paid
.venv/Scripts/python -m kg extract --pages 4-9                              # paid
.venv/Scripts/python -m kg load
```

- `transcribe` caches each page in `data/pages/` (with its image) and skips it next time unless the page, model or
  prompt version changed. A cut-off reply is not cached.
- `extract` needs a continuous range that includes the first page of each lesson. It overwrites `data/extraction.json`,
  so pass every page you want in the graph.
- `load` replaces this book's nodes with the content of `data/extraction.json`.

Browse the graph at <http://localhost:7474> (user `neo4j`). Example: exercises for each skill.

```cypher
MATCH (e:Exercise)-[:PRACTICES]->(s:Skill), (e)-[r:SOURCED_FROM]->(p:Page)
RETURN s.name, e.section, e.number, r.quote, p.pdf_page ORDER BY s.name, p.pdf_page
```

## Graph

```text
(Book)-[:HAS_LESSON]->(Lesson)-[:HAS_TEXT]->(Text)-[:WRITTEN_BY|HAS_GENRE]->(Author|Genre)
(Lesson)-[:HAS_EXERCISE]->(Exercise)-[:ABOUT]->(Text)
(Exercise)-[:PRACTICES|MENTIONS]->(Skill|Concept)
(Exercise|Text)-[:SOURCED_FROM {quote}]->(Page)
```

Skills and genres come from the fixed lists in `kg/taxonomy.py`.

## Checks and their limits

- Answer guides are excluded: only lines after a lesson heading and before the next answer-guide heading are used. This
  depends on the transcription marking those headings, so review new results.
- An item is dropped if its quote is not on the stated page. Unknown skills, genres and links are removed, as are
  authors and concepts that do not appear in the lesson. Review the reported problems.
- These checks compare against the transcription, **not** the page image. Compare samples with `data/pages/*.png`,
  especially poems and quoted passages. Skill and genre labels are model judgements.

## Tests

Offline, with self-written sample content:

```bash
.venv/Scripts/python -m unittest discover -s tests
```
