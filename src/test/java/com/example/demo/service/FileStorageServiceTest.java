package com.example.demo.service;

import com.example.demo.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileStorageServiceTest {

    private static final byte[] PNG_HEADER = {
            (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A
    };

    @TempDir
    Path tempDir;

    @Test
    void detectsImageTypeFromBytesInsteadOfTheBrowserContentType() throws Exception {
        FileStorageService storage = new FileStorageService(tempDir.toString());
        MockMultipartFile file = new MockMultipartFile(
                "image", "not-really-a-png.txt", "text/plain", PNG_HEADER);

        String imageUrl = storage.storeProductImage(file);

        assertTrue(imageUrl.endsWith(".png"));
        assertTrue(Files.exists(tempDir.resolve("products")
                .resolve(imageUrl.substring(imageUrl.lastIndexOf('/') + 1))));
    }

    @Test
    void rejectsFilesWithoutAnAllowedImageSignature() {
        FileStorageService storage = new FileStorageService(tempDir.toString());
        MockMultipartFile file = new MockMultipartFile(
                "image", "image.png", "image/png", "not an image".getBytes());

        assertThrows(BusinessException.class, () -> storage.storeProductImage(file));
    }

    @Test
    void rejectsImagesLargerThanFiveMegabytes() {
        FileStorageService storage = new FileStorageService(tempDir.toString());
        byte[] oversized = new byte[5 * 1024 * 1024 + 1];
        MockMultipartFile file = new MockMultipartFile(
                "image", "large.png", "image/png", oversized);

        assertThrows(BusinessException.class, () -> storage.storeProductImage(file));
    }

    @Test
    void rejectsOversizedSecondHandPhoto() {
        FileStorageService storage = new FileStorageService(tempDir.toString());
        MockMultipartFile file = new MockMultipartFile(
                "images", "large.jpg", "image/jpeg", new byte[5 * 1024 * 1024 + 1]);

        assertThrows(BusinessException.class, () -> storage.storeSecondHandImage(file));
    }

    @Test
    void rejectsFakeSecondHandImageEvenWhenItHasAnImageHeader() {
        FileStorageService storage = new FileStorageService(tempDir.toString());
        MockMultipartFile file = new MockMultipartFile(
                "images", "fake.png", "image/png", PNG_HEADER);

        assertThrows(BusinessException.class, () -> storage.storeSecondHandImage(file));
    }

    @Test
    void decodesAndResizesSecondHandPhotoBeforeSaving() throws Exception {
        FileStorageService storage = new FileStorageService(tempDir.toString());
        BufferedImage source = new BufferedImage(2400, 1200, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(source, "png", bytes);
        MockMultipartFile file = new MockMultipartFile(
                "images", "front.png", "image/png", bytes.toByteArray());

        String imageUrl = storage.storeSecondHandImage(file);
        Path saved = tempDir.resolve("products")
                .resolve(imageUrl.substring(imageUrl.lastIndexOf('/') + 1));
        BufferedImage result = ImageIO.read(saved.toFile());

        assertTrue(imageUrl.endsWith(".jpg"));
        assertTrue(result.getWidth() <= 1920);
        assertTrue(result.getHeight() <= 1920);
        assertEquals(1920, result.getWidth());
    }

    @Test
    void acceptsAndReencodesWebpSecondHandPhoto() throws Exception {
        FileStorageService storage = new FileStorageService(tempDir.toString());
        BufferedImage source = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(source, "webp", bytes));
        MockMultipartFile file = new MockMultipartFile(
                "images", "back.webp", "image/webp", bytes.toByteArray());

        String imageUrl = storage.storeSecondHandImage(file);
        Path saved = tempDir.resolve("products")
                .resolve(imageUrl.substring(imageUrl.lastIndexOf('/') + 1));

        assertTrue(imageUrl.endsWith(".jpg"));
        assertTrue(ImageIO.read(saved.toFile()) != null);
    }
}
