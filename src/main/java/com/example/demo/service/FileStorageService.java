package com.example.demo.service;

import com.example.demo.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class FileStorageService {

    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final long MAX_PIXELS = 40_000_000L;
    private static final int MAX_DIMENSION = 1920;
    private static final String URL_PREFIX = "/uploads/products/";
    private static final Set<String> SECOND_HAND_FORMATS = Set.of("jpeg", "jpg", "png", "webp");

    private final Path productDir;

    public FileStorageService(@Value("${app.upload-dir:uploads}") String uploadDir) {
        this.productDir = Paths.get(uploadDir).toAbsolutePath().normalize().resolve("products");
        try {
            Files.createDirectories(productDir);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot create upload folder: " + productDir, e);
        }
    }

    /** Folder served at /uploads/** */
    public Path getUploadRoot() {
        return productDir.getParent();
    }

    /** Saves the image and returns its public URL, for example /uploads/products/abc.jpg */
    public String storeProductImage(MultipartFile file) {
        if (file.getSize() > MAX_BYTES) {
            throw new BusinessException("Image must be 5 MB or smaller");
        }
        byte[] data;
        try {
            data = file.getBytes();
        } catch (IOException e) {
            throw new BusinessException("Could not read the image file");
        }
        if (data.length > MAX_BYTES) {
            throw new BusinessException("Image must be 5 MB or smaller");
        }
        String extension = detectExtension(data);
        if (extension == null) {
            throw new BusinessException("Only JPG, PNG, GIF or WEBP images are allowed");
        }
        String filename = UUID.randomUUID() + "." + extension;
        try {
            Files.write(productDir.resolve(filename), data);
        } catch (IOException e) {
            throw new BusinessException("Could not save the image");
        }
        return URL_PREFIX + filename;
    }

    public String storeSecondHandImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("Choose a photo to upload");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new BusinessException("Each photo must be 5 MB or smaller");
        }

        try {
            byte[] data = file.getBytes();
            if (data.length == 0 || data.length > MAX_BYTES) {
                throw new BusinessException("Each photo must be 5 MB or smaller");
            }
            BufferedImage decoded = decodeSecondHandImage(data);
            BufferedImage resized = resize(decoded);
            byte[] jpeg = encodeJpeg(resized);
            String filename = UUID.randomUUID() + ".jpg";
            Files.write(productDir.resolve(filename), jpeg);
            return URL_PREFIX + filename;
        } catch (IOException e) {
            throw new BusinessException("Could not process or save the photo");
        }
    }

    public void delete(String imageUrl) {
        if (imageUrl == null || !imageUrl.startsWith(URL_PREFIX)) {
            return;
        }
        String filename = imageUrl.substring(imageUrl.lastIndexOf('/') + 1);
        Path target = productDir.resolve(filename).normalize();
        if (!target.startsWith(productDir)) {
            return;
        }
        try {
            Files.deleteIfExists(target);
        } catch (IOException ignored) {
            // a leftover file is harmless
        }
    }

    private static String detectExtension(byte[] d) {
        if (d.length >= 3 && (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8 && (d[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        if (d.length >= 8
                && (d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G'
                && d[4] == 0x0D && d[5] == 0x0A && d[6] == 0x1A && d[7] == 0x0A) {
            return "png";
        }
        if (d.length >= 6 && d[0] == 'G' && d[1] == 'I' && d[2] == 'F' && d[3] == '8'
                && (d[4] == '7' || d[4] == '9') && d[5] == 'a') {
            return "gif";
        }
        if (d.length >= 12 && d[0] == 'R' && d[1] == 'I' && d[2] == 'F' && d[3] == 'F'
                && d[8] == 'W' && d[9] == 'E' && d[10] == 'B' && d[11] == 'P') {
            return "webp";
        }
        return null;
    }

    private static BufferedImage decodeSecondHandImage(byte[] data) throws IOException {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            if (input == null) {
                throw new BusinessException("The uploaded file is not a valid JPG, PNG or WebP photo");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new BusinessException("The uploaded file is not a valid JPG, PNG or WebP photo");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!SECOND_HAND_FORMATS.contains(format)) {
                    throw new BusinessException("Only JPG, PNG or WebP photos are allowed");
                }
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || (long) width * height > MAX_PIXELS) {
                    throw new BusinessException("Photo dimensions are too large to process safely");
                }
                BufferedImage image = reader.read(0);
                if (image == null) {
                    throw new BusinessException("The uploaded file is not a decodable photo");
                }
                return image;
            } finally {
                reader.dispose();
            }
        }
    }

    private static BufferedImage resize(BufferedImage source) {
        double scale = Math.min(1.0, (double) MAX_DIMENSION / Math.max(source.getWidth(), source.getHeight()));
        int width = Math.max(1, (int) Math.round(source.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(source.getHeight() * scale));
        BufferedImage target = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = target.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, width, height);
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.drawImage(source, 0, 0, width, height, null);
        } finally {
            graphics.dispose();
        }
        return target;
    }

    private static byte[] encodeJpeg(BufferedImage image) throws IOException {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpg");
        if (!writers.hasNext()) {
            throw new IllegalStateException("No JPEG image writer is available");
        }
        ImageWriter writer = writers.next();
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream();
             ImageOutputStream output = ImageIO.createImageOutputStream(bytes)) {
            writer.setOutput(output);
            ImageWriteParam parameters = writer.getDefaultWriteParam();
            if (parameters.canWriteCompressed()) {
                parameters.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                parameters.setCompressionQuality(0.86f);
            }
            writer.write(null, new IIOImage(image, null, null), parameters);
            output.flush();
            return bytes.toByteArray();
        } finally {
            writer.dispose();
        }
    }
}