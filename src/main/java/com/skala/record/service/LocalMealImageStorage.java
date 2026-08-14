package com.skala.record.service;

import com.skala.record.config.MealImageProperties;
import com.skala.record.exception.MealAnalysisException;
import com.skala.record.dto.OptimizedImage;
import com.skala.record.dto.StoredMealImage;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

@Component
public class LocalMealImageStorage implements MealImageStorage {

    private final Path root;

    public LocalMealImageStorage(MealImageProperties properties) {
        this.root = properties.storageDirectory()
                .toAbsolutePath()
                .normalize();
    }

    @Override
    public String save(UUID analysisId, OptimizedImage image) {
        String objectKey = analysisId + ".jpg";
        Path target = resolve(objectKey);
        Path temporary = null;
        try {
            Files.createDirectories(root);
            temporary = Files.createTempFile(root, analysisId + "-", ".tmp");
            Files.write(
                    temporary,
                    image.bytes(),
                    StandardOpenOption.TRUNCATE_EXISTING
            );
            try {
                Files.move(
                        temporary,
                        target,
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING
                );
            } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                Files.move(
                        temporary,
                        target,
                        StandardCopyOption.REPLACE_EXISTING
                );
            }
            return objectKey;
        } catch (IOException exception) {
            safelyDelete(temporary);
            throw storageException(exception);
        }
    }

    @Override
    public StoredMealImage load(String objectKey) {
        try {
            return new StoredMealImage(
                    Files.readAllBytes(resolve(objectKey)),
                    "image/jpeg"
            );
        } catch (IOException exception) {
            throw new MealAnalysisException(
                    HttpStatus.NOT_FOUND,
                    "MEAL_IMAGE_NOT_FOUND",
                    "분석 이미지를 찾을 수 없습니다.",
                    exception
            );
        }
    }

    @Override
    public void delete(String objectKey) {
        if (objectKey == null || objectKey.isBlank()) {
            return;
        }
        safelyDelete(resolve(objectKey));
    }

    private Path resolve(String objectKey) {
        Path resolved = root.resolve(objectKey).normalize();
        if (!resolved.startsWith(root)) {
            throw new MealAnalysisException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_IMAGE_KEY",
                    "잘못된 이미지 경로입니다."
            );
        }
        return resolved;
    }

    private void safelyDelete(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // The original storage error is more useful than a cleanup error.
        }
    }

    private MealAnalysisException storageException(IOException cause) {
        return new MealAnalysisException(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "IMAGE_STORAGE_FAILED",
                "분석 이미지를 저장하지 못했습니다.",
                cause
        );
    }
}
