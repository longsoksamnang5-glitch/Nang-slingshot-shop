package com.example.demo.service;

import com.example.demo.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

@Service
public class FileStorageService {

    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final String URL_PREFIX = "/uploads/products/";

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
}