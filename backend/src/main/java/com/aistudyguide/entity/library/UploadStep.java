package com.aistudyguide.entity.library;

/**
 * The tasks of processing an admin document, in order. This is the only definition of the pipeline: the API returns the
 * list, so progress totals are never hard-coded elsewhere. Only add a step that really runs.
 */
public enum UploadStep {
    /** The server has the whole file and has checked the title, grade and size. */
    RECEIVE,
    CHECK_TYPE,
    SAFETY_SCAN,
    CHECK_PDF,
    STORE
}
