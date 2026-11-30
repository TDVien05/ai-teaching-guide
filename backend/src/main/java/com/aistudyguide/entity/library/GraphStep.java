package com.aistudyguide.entity.library;

/** The tasks of building the knowledge graph from a stored document. They follow the {@link UploadStep} tasks. */
public enum GraphStep {
    /** The vision model reads every page. */
    TRANSCRIBE,
    /** Texts and exercises are extracted per lesson and checked against the page text. */
    EXTRACT,
    /** The checked items are written to Neo4j. */
    BUILD_GRAPH
}
