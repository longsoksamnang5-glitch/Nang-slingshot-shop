package com.example.demo.service;

import com.example.demo.Entity.AppSetting;
import com.example.demo.Repository.AppSettingRepository;
import com.example.demo.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class HomeCoverServiceTest {

    @TempDir
    Path uploadRoot;

    private AppSettingRepository settingRepository;
    private HomeCoverService service;

    @BeforeEach
    void setUp() {
        settingRepository = mock(AppSettingRepository.class);
        service = new HomeCoverService(settingRepository, uploadRoot.toString());
    }

    @Test
    void defaultsToStaticCoverWhenNoUploadedCoverIsConfigured() {
        HomeCoverService.CoverImages images = service.getCoverImages();

        assertEquals(HomeCoverService.DEFAULT_COVER_URL, images.desktopUrl());
        assertEquals(HomeCoverService.DEFAULT_COVER_URL, images.mobileUrl());
    }

    @Test
    void storesImagesWithByteDetectedExtensionAndPersistsSettingKeys() {
        MockMultipartFile desktop = image("desktop.png", pngBytes());
        MockMultipartFile mobile = image("mobile.jpg", new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});

        service.save(desktop, mobile);

        var savedSettings = org.mockito.ArgumentCaptor.forClass(AppSetting.class);
        verify(settingRepository, times(2)).saveAndFlush(savedSettings.capture());
        assertEquals(HomeCoverService.DESKTOP_KEY, savedSettings.getAllValues().get(0).getKey());
        assertTrue(savedSettings.getAllValues().get(0).getValue().endsWith(".png"));
        assertEquals(HomeCoverService.MOBILE_KEY, savedSettings.getAllValues().get(1).getKey());
        assertTrue(savedSettings.getAllValues().get(1).getValue().endsWith(".jpg"));
        assertTrue(Files.exists(uploadRoot.resolve("covers")
                .resolve(savedSettings.getAllValues().get(0).getValue())));
        assertTrue(Files.exists(uploadRoot.resolve("covers")
                .resolve(savedSettings.getAllValues().get(1).getValue())));
    }

    @Test
    void rejectsBytesThatDoNotMatchAnAllowedImageSignature() {
        MockMultipartFile spoofed = image("cover.jpg", "not an image".getBytes());

        assertThrows(BusinessException.class, () -> service.save(spoofed, null));

        verify(settingRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsImagesLargerThanFiveMegabytes() {
        byte[] oversized = new byte[5 * 1024 * 1024 + 1];
        oversized[0] = (byte) 0xFF;
        oversized[1] = (byte) 0xD8;
        oversized[2] = (byte) 0xFF;

        assertThrows(BusinessException.class,
                () -> service.save(image("cover.jpg", oversized), null));

        verify(settingRepository, never()).saveAndFlush(any());
    }

    @Test
    void replacingAndResettingCoversDeleteThePreviousManagedFiles() throws IOException {
        String oldDesktopName = UUID.randomUUID() + ".png";
        String oldMobileName = UUID.randomUUID() + ".jpg";
        Path covers = Files.createDirectories(uploadRoot.resolve("covers"));
        Path oldDesktop = Files.write(covers.resolve(oldDesktopName), pngBytes());
        Path oldMobile = Files.write(covers.resolve(oldMobileName),
                new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});
        when(settingRepository.findById(HomeCoverService.DESKTOP_KEY))
                .thenReturn(Optional.of(new AppSetting(HomeCoverService.DESKTOP_KEY, oldDesktopName)));
        when(settingRepository.findById(HomeCoverService.MOBILE_KEY))
                .thenReturn(Optional.of(new AppSetting(HomeCoverService.MOBILE_KEY, oldMobileName)));

        service.save(image("replacement.png", pngBytes()), null);

        assertFalse(Files.exists(oldDesktop));
        assertTrue(Files.exists(oldMobile));
        service.reset();
        assertFalse(Files.exists(oldMobile));
        verify(settingRepository, times(2)).delete(any(AppSetting.class));
    }

    private static MockMultipartFile image(String name, byte[] bytes) {
        return new MockMultipartFile("image", name, "application/octet-stream", bytes);
    }

    private static byte[] pngBytes() {
        return new byte[]{
                (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A,
                0, 0, 0, 0
        };
    }
}
