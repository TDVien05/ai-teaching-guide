package com.aistudyguide.services.attachment;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.contentstream.PDFStreamEngine;
import org.apache.pdfbox.contentstream.operator.DrawObject;
import org.apache.pdfbox.contentstream.operator.Operator;
import org.apache.pdfbox.contentstream.operator.state.Concatenate;
import org.apache.pdfbox.contentstream.operator.state.Restore;
import org.apache.pdfbox.contentstream.operator.state.Save;
import org.apache.pdfbox.contentstream.operator.state.SetGraphicsStateParameters;
import org.apache.pdfbox.contentstream.operator.state.SetMatrix;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSDocument;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.cos.COSObjectKey;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.util.Matrix;

/**
 * Reads PDFs with PDFBox (no JavaScript/macro execution). For each page: the text layer, the number of embedded images
 * and the share of the page they cover, the number of vector paths (geometry drawn in Word/GeoGebra is usually vector),
 * and a render of the page to send to the vision model when it is a scan or contains drawings.
 */
public final class PdfInspector implements AutoCloseable {

    public record PageAnalysis(int pageIndex, String text, int nonWhitespaceChars, int imageCount,
                               double imageCoverage, int curveOps, int lineOps) {
    }

    public static class InvalidPdfException extends Exception {
        private final String code;

        InvalidPdfException(String code) {
            super(code);
            this.code = code;
        }

        public String getCode() {
            return code;
        }
    }

    private final PDDocument document;
    private final PDFRenderer renderer;

    private PdfInspector(PDDocument document) {
        this.document = document;
        this.renderer = new PDFRenderer(document);
    }

    public static PdfInspector open(byte[] bytes) throws InvalidPdfException {
        try {
            PDDocument doc = Loader.loadPDF(bytes);
            if (doc.isEncrypted()) {
                doc.close();
                throw new InvalidPdfException("PDF_ENCRYPTED");
            }
            return new PdfInspector(doc);
        } catch (InvalidPasswordException e) {
            throw new InvalidPdfException("PDF_ENCRYPTED");
        } catch (IOException e) {
            throw new InvalidPdfException("FILE_CORRUPTED");
        }
    }

    public int pageCount() {
        return document.getNumberOfPages();
    }

    private static final Set<COSName> ACTIVE_KEYS = Set.of(
            COSName.getPDFName("JS"), COSName.getPDFName("JavaScript"), COSName.getPDFName("RichMedia"), COSName.getPDFName("XFA"),
            COSName.getPDFName("Launch"));
    private static final COSName EMBEDDED_FILES = COSName.getPDFName("EmbeddedFiles");
    private static final Set<COSName> ACTIVE_ACTIONS = Set.of(
            COSName.getPDFName("JavaScript"), COSName.getPDFName("Launch"), COSName.getPDFName("RichMediaExecute"),
            COSName.getPDFName("ImportData"));

    /**
     * Walks every object (including objects inside compressed object streams, which a raw string scan cannot see) to find
     * JavaScript, Launch, ordinary embedded files, RichMedia and XFA. Skips embedded file specs that belong only to
     * C2PA Content Credentials Associated Files, which are PDF provenance metadata.
     */
    public boolean hasActiveContent() {
        COSDocument cos = document.getDocument();
        for (COSObjectKey key : cos.getXrefTable().keySet()) {
            COSObject object = cos.getObjectFromPool(key);
            COSBase base = object == null ? null : object.getObject();
            if (base instanceof COSDictionary dict) {
                if (COSName.getPDFName("EmbeddedFile").equals(dict.getCOSName(COSName.TYPE))
                        && !isC2paCredential(dict)) {
                    return true;
                }
                for (COSName k : dict.keySet()) {
                    if (COSName.getPDFName("EmbeddedFile").equals(k) && isC2paCredential(dict)) {
                        continue;
                    }
                    if (ACTIVE_KEYS.contains(k)) {
                        return true;
                    }
                }
                if (dict.containsKey(EMBEDDED_FILES) && !containsOnlyC2paCredentials(dict)) {
                    return true;
                }
                COSName action = dict.getCOSName(COSName.S);
                if (action != null && ACTIVE_ACTIONS.contains(action)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isC2paCredential(COSDictionary streamDictionary) {
        COSBase subtype = streamDictionary.getDictionaryObject(COSName.SUBTYPE);
        return subtype instanceof COSName name && "application/c2pa".equals(name.getName());
    }

    private static boolean containsOnlyC2paCredentials(COSDictionary namesDictionary) {
        COSBase embedded = namesDictionary.getDictionaryObject(EMBEDDED_FILES);
        if (!(embedded instanceof COSDictionary embeddedNames)) return false;
        COSBase names = embeddedNames.getDictionaryObject(COSName.getPDFName("Names"));
        if (!(names instanceof org.apache.pdfbox.cos.COSArray array) || array.size() == 0 || array.size() % 2 != 0) return false;
        for (int i = 1; i < array.size(); i += 2) {
            COSBase spec = array.getObject(i);
            if (!(spec instanceof COSDictionary fileSpec)
                    || !"C2PA_Manifest".equals(fileSpec.getNameAsString(COSName.getPDFName("AFRelationship")))) {
                return false;
            }
            COSBase ef = fileSpec.getDictionaryObject(COSName.getPDFName("EF"));
            if (!(ef instanceof COSDictionary embeddedFiles)
                    || !isC2paCredential(embeddedFiles.getCOSDictionary(COSName.getPDFName("F")))) {
                return false;
            }
        }
        return true;
    }

    public PageAnalysis analyze(int pageIndex) throws IOException {
        PDFTextStripper stripper = new PDFTextStripper();
        stripper.setSortByPosition(true);
        stripper.setStartPage(pageIndex + 1);
        stripper.setEndPage(pageIndex + 1);
        String text = stripper.getText(document).strip();
        int chars = (int) text.codePoints().filter(cp -> !Character.isWhitespace(cp)).count();

        PDPage page = document.getPage(pageIndex);
        GraphicsCounter counter = new GraphicsCounter();
        counter.processPage(page);
        PDRectangle box = page.getCropBox();
        double pageArea = Math.max(1.0, (double) box.getWidth() * box.getHeight());
        double coverage = Math.min(1.0, counter.imageArea / pageArea);
        return new PageAnalysis(pageIndex, text, chars, counter.imageCount, coverage, counter.curveOps, counter.lineOps);
    }

    /** Renders a page to PNG, capping the longest side to control the tokens sent to the vision model. */
    public byte[] renderPng(int pageIndex, float dpi, int maxDimension) throws IOException {
        BufferedImage image = renderer.renderImageWithDPI(pageIndex, dpi, ImageType.RGB);
        return ImagePreparer.toPng(ImagePreparer.scaleDown(image, maxDimension));
    }

    /** Share of "inked" pixels in a low-resolution render, to tell blank pages from pages with text drawn as paths. */
    public double inkRatio(int pageIndex) throws IOException {
        BufferedImage image = renderer.renderImageWithDPI(pageIndex, 36, ImageType.GRAY);
        long ink = 0;
        long total = (long) image.getWidth() * image.getHeight();
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if ((image.getRGB(x, y) & 0xFF) < 200) {
                    ink++;
                }
            }
        }
        return total == 0 ? 0 : (double) ink / total;
    }

    @Override
    public void close() throws IOException {
        document.close();
    }

    /** Counts embedded images (with their displayed area according to the CTM) and line/curve drawing operators. */
    private static final class GraphicsCounter extends PDFStreamEngine {
        int imageCount;
        double imageArea;
        int curveOps;
        int lineOps;

        GraphicsCounter() {
            addOperator(new Concatenate(this));
            addOperator(new DrawObject(this));
            addOperator(new SetGraphicsStateParameters(this));
            addOperator(new Save(this));
            addOperator(new Restore(this));
            addOperator(new SetMatrix(this));
        }

        @Override
        protected void processOperator(Operator operator, List<COSBase> operands) throws IOException {
            String name = operator.getName();
            switch (name) {
                case "c", "v", "y" -> curveOps++;
                case "l" -> lineOps++;
                default -> {
                }
            }
            if ("Do".equals(name) && !operands.isEmpty() && operands.get(0) instanceof COSName objectName) {
                PDXObject xobject = getResources().getXObject(objectName);
                if (xobject instanceof PDImageXObject) {
                    Matrix ctm = getGraphicsState().getCurrentTransformationMatrix();
                    imageArea += Math.abs((double) ctm.getScalingFactorX() * ctm.getScalingFactorY());
                    imageCount++;
                    return;
                }
            }
            super.processOperator(operator, operands);
        }
    }
}
