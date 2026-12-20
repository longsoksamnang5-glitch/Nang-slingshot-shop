package com.example.demo.service;

import com.example.demo.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;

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
}
