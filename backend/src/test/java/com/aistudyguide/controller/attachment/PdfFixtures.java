package com.aistudyguide.controller.attachment;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import javax.imageio.ImageIO;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionJavaScript;

/** Generates sample PDFs/images for tests (no real data). Standard PDF fonts only support ASCII, so text has no diacritics. */
public final class PdfFixtures {

    private PdfFixtures() {
    }

    /** A page with only a text layer. */
    public static byte[] textPdf(List<String> lines) throws IOException {
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                writeLines(cs, lines, 760);
            }
            return save(doc);
        }
    }

    /** A "scanned" page: a single full-page image and no text layer. */
    public static byte[] scannedPdf() throws IOException {
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            PDImageXObject image = LosslessFactory.createFromImage(doc, textImage("Bai 1: Tinh dien tich tam giac", 1200, 1700));
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.drawImage(image, 0, 0, PDRectangle.A4.getWidth(), PDRectangle.A4.getHeight());
            }
            return save(doc);
        }
    }

    /** A page with text plus one figure (image) covering about 30% of the page. */
    public static byte[] mixedPdf() throws IOException {
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            PDImageXObject image = LosslessFactory.createFromImage(doc, triangleImage());
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                writeLines(cs, List.of("Bai 2: Cho tam giac ABC vuong tai A nhu hinh ve.",
                        "Tinh do dai canh BC dua vao cac so do tren hinh."), 760);
                cs.drawImage(image, 100, 250, 400, 400);
            }
            return save(doc);
        }
    }

    /** A PDF with an OpenAction JavaScript (must be blocked), saved with compressed object streams. */
    public static byte[] javascriptPdf() throws IOException {
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                writeLines(cs, List.of("Bai tap binh thuong co chua ma JavaScript an ben trong tep nay."), 760);
            }
            doc.getDocumentCatalog().setOpenAction(new PDActionJavaScript("app.alert('x');"));
            return save(doc);
        }
    }

    public static byte[] pngImage() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(textImage("Cau 3: Giai phuong trinh", 800, 400), "png", out);
        return out.toByteArray();
    }

    private static void writeLines(PDPageContentStream cs, List<String> lines, float startY) throws IOException {
        cs.beginText();
        cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
        cs.newLineAtOffset(50, startY);
        for (String line : lines) {
            cs.showText(line);
            cs.newLineAtOffset(0, -18);
        }
        cs.endText();
    }

    private static BufferedImage textImage(String text, int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, w, h);
        g.setColor(Color.BLACK);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 40));
        g.drawString(text, 40, 120);
        g.dispose();
        return img;
    }

    private static BufferedImage triangleImage() {
        BufferedImage img = new BufferedImage(400, 400, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 400, 400);
        g.setColor(Color.BLACK);
        g.drawPolygon(new int[]{50, 50, 350}, new int[]{50, 350, 350}, 3);
        g.dispose();
        return img;
    }

    private static byte[] save(PDDocument doc) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        doc.save(out);
        return out.toByteArray();
    }
}
