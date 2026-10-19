package com.aistudyguide.attachment;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/**
 * Kiểm tra kích thước ảnh TRƯỚC khi giải mã (chống "decompression bomb") và thu nhỏ ảnh lớn trước khi gửi
 * cho model vision để giảm token/chi phí. WEBP không có decoder trong JDK nên được gửi nguyên trạng.
 */
public final class ImagePreparer {

    public static final int MAX_DIMENSION_FOR_VISION = 2000;
    static final long MAX_PIXELS = 50_000_000L;
    static final int MIN_DIMENSION = 32;

    public record Dimensions(int width, int height) {
    }

    public record PreparedImage(byte[] bytes, String mediaType) {
    }

    public static class InvalidImageException extends Exception {
        private final String code;

        InvalidImageException(String code) {
            super(code);
            this.code = code;
        }

        public String getCode() {
            return code;
        }
    }

    private ImagePreparer() {
    }

    /** Đọc kích thước từ header; {@code null} nếu định dạng không có reader (WEBP). */
    public static Dimensions dimensions(byte[] bytes) throws InvalidImageException {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                return null;
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                return new Dimensions(reader.getWidth(0), reader.getHeight(0));
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw new InvalidImageException("IMAGE_CORRUPTED");
        }
    }

    public static void validate(byte[] bytes) throws InvalidImageException {
        Dimensions d = dimensions(bytes);
        if (d == null) {
            return;
        }
        if ((long) d.width() * d.height() > MAX_PIXELS) {
            throw new InvalidImageException("IMAGE_TOO_LARGE");
        }
        if (d.width() < MIN_DIMENSION || d.height() < MIN_DIMENSION) {
            throw new InvalidImageException("IMAGE_TOO_SMALL");
        }
    }

    public static PreparedImage prepareForVision(byte[] bytes, String mediaType) throws InvalidImageException {
        validate(bytes);
        Dimensions d = dimensions(bytes);
        if (d == null || Math.max(d.width(), d.height()) <= MAX_DIMENSION_FOR_VISION) {
            return new PreparedImage(bytes, mediaType);
        }
        try {
            BufferedImage source = ImageIO.read(new ByteArrayInputStream(bytes));
            if (source == null) {
                throw new InvalidImageException("IMAGE_CORRUPTED");
            }
            return new PreparedImage(toJpeg(scaleDown(source, MAX_DIMENSION_FOR_VISION)), "image/jpeg");
        } catch (IOException e) {
            throw new InvalidImageException("IMAGE_CORRUPTED");
        }
    }

    static BufferedImage scaleDown(BufferedImage source, int maxDimension) {
        double scale = Math.min(1.0, (double) maxDimension / Math.max(source.getWidth(), source.getHeight()));
        if (scale >= 1.0) {
            return source;
        }
        int w = Math.max(1, (int) Math.round(source.getWidth() * scale));
        int h = Math.max(1, (int) Math.round(source.getHeight() * scale));
        BufferedImage target = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = target.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(source, 0, 0, w, h, java.awt.Color.WHITE, null);
        } finally {
            g.dispose();
        }
        return target;
    }

    static byte[] toJpeg(BufferedImage image) throws IOException {
        BufferedImage rgb = image;
        if (image.getType() != BufferedImage.TYPE_INT_RGB) {
            rgb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = rgb.createGraphics();
            g.drawImage(image, 0, 0, java.awt.Color.WHITE, null);
            g.dispose();
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(rgb, "jpg", out);
        return out.toByteArray();
    }

    static byte[] toPng(BufferedImage image) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }
}
