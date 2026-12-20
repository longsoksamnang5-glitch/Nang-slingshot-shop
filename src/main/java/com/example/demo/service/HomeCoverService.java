package com.example.demo.service;

import com.example.demo.Entity.AppSetting;
import com.example.demo.Repository.AppSettingRepository;
import com.example.demo.exception.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class HomeCoverService {

    public static final String DESKTOP_KEY = "shop.cover-image";
    public static final String MOBILE_KEY = "shop.cover-image-mobile";
    public static final String DEFAULT_COVER_URL = "/images/cover.jpg";

    private static final Logger log = LoggerFactory.getLogger(HomeCoverService.class);
    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final String URL_PREFIX = "/uploads/covers/";

    private final AppSettingRepository settingRepository;
    private final Path coverDirectory;

    public HomeCoverService(AppSettingRepository settingRepository,
                            @Value("${app.upload-dir:uploads}") String uploadDir) {
        this.settingRepository = settingRepository;
        this.coverDirectory = Paths.get(uploadDir).toAbsolutePath().normalize().resolve("covers");
        try {
            Files.createDirectories(coverDirectory);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot create cover upload folder: " + coverDirectory, e);
        }
    }

    @Transactional(readOnly = true)
    public CoverImages getCoverImages() {
        String desktopFilename = setting(DESKTOP_KEY).orElse(null);
        String desktopUrl = coverUrl(desktopFilename).orElse(DEFAULT_COVER_URL);
        String mobileUrl = setting(MOBILE_KEY)
                .flatMap(HomeCoverService::coverUrl)
                .orElse(desktopUrl);
        return new CoverImages(desktopUrl, mobileUrl);
    }

    @Transactional
    public void save(MultipartFile desktopImage, MultipartFile mobileImage) {
        boolean hasDesktop = hasFile(desktopImage);
        boolean hasMobile = hasFile(mobileImage);
        String oldDesktop = setting(DESKTOP_KEY).orElse(null);
        String oldMobile = setting(MOBILE_KEY).orElse(null);
        if (!hasDesktop && !hasMobile && oldDesktop == null) {
            throw new BusinessException("Choose a desktop cover image to upload");
        }

        List<Path> newlyStored = new ArrayList<>();
        try {
            String nextDesktop = hasDesktop ? store(desktopImage, newlyStored) : oldDesktop;
            String nextMobile = hasMobile ? store(mobileImage, newlyStored) : oldMobile;
            if (nextDesktop != null) {
                settingRepository.saveAndFlush(new AppSetting(DESKTOP_KEY, nextDesktop));
            }
            if (nextMobile != null) {
                settingRepository.saveAndFlush(new AppSetting(MOBILE_KEY, nextMobile));
            }
            scheduleDelete(hasDesktop ? oldDesktop : null);
            scheduleDelete(hasMobile ? oldMobile : null);
            scheduleRollbackCleanup(newlyStored);
        } catch (RuntimeException e) {
            newlyStored.forEach(this::deleteFile);
            throw e;
        }
    }

    @Transactional
    public void reset() {
        String oldDesktop = setting(DESKTOP_KEY).orElse(null);
        String oldMobile = setting(MOBILE_KEY).orElse(null);
        settingRepository.findById(DESKTOP_KEY).ifPresent(settingRepository::delete);
        settingRepository.findById(MOBILE_KEY).ifPresent(settingRepository::delete);
        scheduleDelete(oldDesktop);
        scheduleDelete(oldMobile);
    }

    private String store(MultipartFile file, List<Path> newlyStored) {
        byte[] bytes;
        try {
            if (file.getSize() > MAX_BYTES) {
                throw new BusinessException("Cover images must be 5 MB or smaller");
            }
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BusinessException("Could not read the cover image");
        }
        if (bytes.length == 0) {
            throw new BusinessException("The selected cover image is empty");
        }
        if (bytes.length > MAX_BYTES) {
            throw new BusinessException("Cover images must be 5 MB or smaller");
        }
        String extension = detectExtension(bytes);
        if (extension == null) {
            throw new BusinessException("Only JPG, PNG or WEBP cover images are allowed");
        }

        String filename = UUID.randomUUID() + "." + extension;
        Path target = coverDirectory.resolve(filename);
        try {
            Files.write(target, bytes);
        } catch (IOException e) {
            throw new BusinessException("Could not save the cover image");
        }
        newlyStored.add(target);
        return filename;
    }

    private Optional<String> setting(String key) {
        return settingRepository.findById(key)
                .map(AppSetting::getValue)
                .filter(value -> value != null && !value.isBlank());
    }

    private static Optional<String> coverUrl(String filename) {
        if (filename == null || !filename.matches(
                "[0-9a-fA-F-]{36}\\.(jpg|png|webp)")) {
            return Optional.empty();
        }
        return Optional.of(URL_PREFIX + filename);
    }

    private static boolean hasFile(MultipartFile file) {
        return file != null && !file.isEmpty();
    }

    private void scheduleDelete(String filename) {
        Path oldFile = managedFile(filename);
        if (oldFile == null) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deleteFile(oldFile);
                }
            });
        } else {
            deleteFile(oldFile);
        }
    }

    private void scheduleRollbackCleanup(List<Path> newlyStored) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        List<Path> storedFiles = List.copyOf(newlyStored);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    storedFiles.forEach(HomeCoverService.this::deleteFile);
                }
            }
        });
    }

    private Path managedFile(String filename) {
        if (filename == null || !filename.matches(
                "[0-9a-fA-F-]{36}\\.(jpg|png|webp)")) {
            return null;
        }
        Path target = coverDirectory.resolve(filename).normalize();
        return target.startsWith(coverDirectory) ? target : null;
    }

    private void deleteFile(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            log.warn("Could not delete old cover image {}", path, e);
        }
    }

    private static String detectExtension(byte[] data) {
        if (data.length >= 3 && (data[0] & 0xFF) == 0xFF
                && (data[1] & 0xFF) == 0xD8 && (data[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        if (data.length >= 8
                && (data[0] & 0xFF) == 0x89 && data[1] == 'P' && data[2] == 'N' && data[3] == 'G'
                && (data[4] & 0xFF) == 0x0D && (data[5] & 0xFF) == 0x0A
                && (data[6] & 0xFF) == 0x1A && (data[7] & 0xFF) == 0x0A) {
            return "png";
        }
        if (data.length >= 12 && data[0] == 'R' && data[1] == 'I' && data[2] == 'F'
                && data[3] == 'F' && data[8] == 'W' && data[9] == 'E'
                && data[10] == 'B' && data[11] == 'P') {
            return "webp";
        }
        return null;
    }

    public record CoverImages(String desktopUrl, String mobileUrl) {
    }
}
