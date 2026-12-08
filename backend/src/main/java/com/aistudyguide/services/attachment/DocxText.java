package com.aistudyguide.services.attachment;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * Plain text of a Word document (.docx), using only the JDK. Reads {@code word/document.xml}; DTDs and external
 * entities are off, unpacked size and entry count are capped, and files carrying macros are refused.
 */
final class DocxText {

    static final int MAX_ENTRIES = 2_000;
    static final long MAX_UNPACKED_BYTES = 40L * 1024 * 1024;
    static final int MAX_XML_BYTES = 8 * 1024 * 1024;

    static final class InvalidDocxException extends Exception {
        private final String code;

        InvalidDocxException(String code) {
            super(code);
            this.code = code;
        }

        String getCode() {
            return code;
        }
    }

    private DocxText() {
    }

    static boolean looksLikeZip(byte[] b) {
        return b.length > 4 && b[0] == 'P' && b[1] == 'K' && b[2] == 3 && b[3] == 4;
    }

    static String read(byte[] content) throws InvalidDocxException {
        byte[] document = null;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(content))) {
            long unpacked = 0;
            int entries = 0;
            byte[] buffer = new byte[8192];
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (++entries > MAX_ENTRIES) {
                    throw new InvalidDocxException("FILE_REJECTED");
                }
                if (entry.getName().endsWith("vbaProject.bin")) {
                    throw new InvalidDocxException("FILE_REJECTED");
                }
                boolean wanted = entry.getName().equals("word/document.xml");
                ByteArrayOutputStream out = wanted ? new ByteArrayOutputStream() : null;
                for (int n = zip.read(buffer); n >= 0; n = zip.read(buffer)) {
                    unpacked += n;
                    if (unpacked > MAX_UNPACKED_BYTES || (wanted && out.size() + n > MAX_XML_BYTES)) {
                        throw new InvalidDocxException("FILE_REJECTED");
                    }
                    if (wanted) {
                        out.write(buffer, 0, n);
                    }
                }
                if (wanted) {
                    document = out.toByteArray();
                }
            }
        } catch (IOException e) {
            throw new InvalidDocxException("FILE_CORRUPTED");
        }
        if (document == null) {
            throw new InvalidDocxException("UNSUPPORTED_FILE_TYPE");
        }
        return text(new ByteArrayInputStream(document));
    }

    private static String text(InputStream xml) throws InvalidDocxException {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        StringBuilder out = new StringBuilder();
        try {
            XMLStreamReader reader = factory.createXMLStreamReader(xml);
            boolean inText = false;
            boolean inTabStops = false;
            while (reader.hasNext()) {
                switch (reader.next()) {
                    case XMLStreamConstants.START_ELEMENT -> {
                        switch (reader.getLocalName()) {
                            case "t" -> inText = true;
                            // <w:tabs> only defines tab stops; a typed tab is a <w:tab/> inside a run.
                            case "tabs" -> inTabStops = true;
                            case "tab" -> {
                                if (!inTabStops) {
                                    out.append('\t');
                                }
                            }
                            case "br", "cr" -> out.append('\n');
                            default -> {
                            }
                        }
                    }
                    case XMLStreamConstants.END_ELEMENT -> {
                        if ("tabs".equals(reader.getLocalName())) {
                            inTabStops = false;
                        } else if ("t".equals(reader.getLocalName())) {
                            inText = false;
                        } else if ("p".equals(reader.getLocalName())) {
                            out.append('\n');
                        }
                    }
                    case XMLStreamConstants.CHARACTERS, XMLStreamConstants.CDATA -> {
                        if (inText) {
                            out.append(reader.getText());
                        }
                    }
                    default -> {
                    }
                }
            }
        } catch (XMLStreamException e) {
            throw new InvalidDocxException("FILE_CORRUPTED");
        }
        return out.toString().strip();
    }
}
