package com.aistudyguide.services.attachment;

import com.aistudyguide.entity.attachment.AttachmentPage.Kind;
import java.io.IOException;

/**
 * Classifies PDF pages to decide whether a vision model is needed:
 * <ul>
 *   <li>{@code SCANNED}: (almost) no text layer, but has an image or "ink" (text turned into drawn paths)
 *       -> render the whole page and have vision transcribe the assignment and describe figures.</li>
 *   <li>{@code MIXED}: has a text layer and significant figures (embedded images cover ≥ 4% of the page, or many vector
 *       paths such as geometry or graphs) -> keep the text layer and have vision describe only figures/diagrams/tables.</li>
 *   <li>{@code TEXT}: text only -> use the text layer, no AI call.</li>
 *   <li>{@code EMPTY}: blank page.</li>
 * </ul>
 */
public final class PageClassifier {

    static final int MIN_TEXT_CHARS = 25;
    static final double MIN_FIGURE_IMAGE_COVERAGE = 0.04;
    static final int MIN_FIGURE_CURVES = 4;
    static final int MIN_FIGURE_LINES = 12;
    static final double MIN_INK_RATIO = 0.003;

    @FunctionalInterface
    public interface InkProbe {
        double inkRatio() throws IOException;
    }

    private PageClassifier() {
    }

    public static Kind classify(PdfInspector.PageAnalysis page, InkProbe ink) throws IOException {
        if (page.nonWhitespaceChars() < MIN_TEXT_CHARS) {
            if (page.imageCount() > 0) {
                return Kind.SCANNED;
            }
            // No images and no text: a blank page, or text that was turned into drawn paths.
            return ink.inkRatio() >= MIN_INK_RATIO ? Kind.SCANNED : Kind.EMPTY;
        }
        boolean hasImageFigure = page.imageCount() > 0 && page.imageCoverage() >= MIN_FIGURE_IMAGE_COVERAGE;
        boolean hasVectorFigure = page.curveOps() >= MIN_FIGURE_CURVES || page.lineOps() >= MIN_FIGURE_LINES;
        return hasImageFigure || hasVectorFigure ? Kind.MIXED : Kind.TEXT;
    }
}
