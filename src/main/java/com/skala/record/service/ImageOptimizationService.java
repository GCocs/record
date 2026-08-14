package com.skala.record.service;

import com.drew.imaging.ImageMetadataReader;
import com.drew.metadata.Metadata;
import com.drew.metadata.exif.ExifIFD0Directory;
import com.skala.record.config.MealImageProperties;
import com.skala.record.dto.OptimizedImage;
import com.skala.record.exception.MealAnalysisException;
import net.coobird.thumbnailator.Thumbnails;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.List;

@Service
public class ImageOptimizationService {

    private static final List<CompressionStep> COMPRESSION_STEPS = List.of(
            new CompressionStep(1280, 0.85f),
            new CompressionStep(1280, 0.80f),
            new CompressionStep(1280, 0.75f),
            new CompressionStep(1152, 0.80f),
            new CompressionStep(1024, 0.80f)
    );

    private final MealImageProperties properties;

    public ImageOptimizationService(MealImageProperties properties) {
        this.properties = properties;
    }

    public OptimizedImage validateAndOptimize(MultipartFile file) {
        if (file == null) {
            throw error(HttpStatus.BAD_REQUEST, "MEAL_IMAGE_REQUIRED",
                    "음식 사진을 등록해 주세요.");
        }
        if (file.isEmpty()) {
            throw error(HttpStatus.BAD_REQUEST, "MEAL_IMAGE_EMPTY",
                    "등록한 이미지가 비어 있습니다.");
        }
        if (file.getSize() > properties.maxUploadBytes()) {
            throw error(HttpStatus.PAYLOAD_TOO_LARGE, "MEAL_IMAGE_TOO_LARGE",
                    "이미지는 10MB 이하로 등록해 주세요.");
        }

        try {
            byte[] originalBytes = file.getBytes();
            DecodedImage decoded = decodeAndValidate(originalBytes);
            int orientation = readExifOrientation(originalBytes);
            BufferedImage normalized = orientNormalizeAndResize(
                    decoded.image(),
                    orientation,
                    properties.targetLongSide()
            );

            BufferedImage encodedImage = null;
            byte[] encodedBytes = null;
            for (CompressionStep step : compressionSteps()) {
                encodedImage = resizeWithoutUpscaling(
                        normalized,
                        Math.min(step.longSide(), properties.targetLongSide())
                );
                encodedBytes = encodeJpeg(encodedImage, step.quality());
                if (encodedBytes.length <= properties.optimizedMaxBytes()) {
                    return optimized(encodedBytes, encodedImage);
                }
            }

            throw error(HttpStatus.UNPROCESSABLE_ENTITY,
                    "MEAL_IMAGE_OPTIMIZATION_FAILED",
                    "이미지를 분석 가능한 크기로 줄이지 못했습니다.");
        } catch (MealAnalysisException exception) {
            throw exception;
        } catch (IOException exception) {
            throw error(HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                    "MEAL_IMAGE_UNSUPPORTED_FORMAT",
                    "JPEG 또는 PNG 이미지만 등록할 수 있습니다.",
                    exception);
        }
    }

    private DecodedImage decodeAndValidate(byte[] bytes) throws IOException {
        String signatureFormat = detectSignature(bytes);
        if (signatureFormat == null) {
            throw error(HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                    "MEAL_IMAGE_UNSUPPORTED_FORMAT",
                    "JPEG 또는 PNG 이미지만 등록할 수 있습니다.");
        }

        try (ImageInputStream input = ImageIO.createImageInputStream(
                new ByteArrayInputStream(bytes)
        )) {
            if (input == null) {
                throw unsupportedFormat();
            }

            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw unsupportedFormat();
            }

            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                String decodedFormat = reader.getFormatName().toLowerCase();
                if (!matchesFormat(signatureFormat, decodedFormat)) {
                    throw unsupportedFormat();
                }

                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                validateDimensions(width, height);

                ImageReadParam readParam = reader.getDefaultReadParam();
                int subsampling = calculateSubsampling(width, height);
                if (subsampling > 1) {
                    readParam.setSourceSubsampling(
                            subsampling,
                            subsampling,
                            0,
                            0
                    );
                }

                BufferedImage image = reader.read(0, readParam);
                if (image == null) {
                    throw unsupportedFormat();
                }
                return new DecodedImage(image);
            } finally {
                reader.dispose();
            }
        }
    }

    int calculateSubsampling(int width, int height) {
        int sourceLongSide = Math.max(width, height);
        return Math.max(1, sourceLongSide / properties.targetLongSide());
    }

    void validateDimensions(int width, int height) {
        long pixelCount = (long) width * height;
        if (width <= 0 || height <= 0) {
            throw error(HttpStatus.UNPROCESSABLE_ENTITY,
                    "MEAL_IMAGE_INVALID_DIMENSION",
                    "이미지 크기를 확인할 수 없습니다.");
        }
        if (pixelCount > properties.maxPixelCount()) {
            throw error(HttpStatus.UNPROCESSABLE_ENTITY,
                    "MEAL_IMAGE_TOO_MANY_PIXELS",
                    "이미지 해상도가 너무 큽니다. %,d픽셀 이하의 이미지를 등록해 주세요."
                            .formatted(properties.maxPixelCount()));
        }
        if (Math.min(width, height) < properties.minShortSide()) {
            throw error(HttpStatus.UNPROCESSABLE_ENTITY,
                    "MEAL_IMAGE_INVALID_DIMENSION",
                    "이미지의 짧은 변은 320px 이상이어야 합니다.");
        }
    }

    private int readExifOrientation(byte[] bytes) {
        try {
            Metadata metadata = ImageMetadataReader.readMetadata(
                    new ByteArrayInputStream(bytes)
            );
            ExifIFD0Directory directory = metadata.getFirstDirectoryOfType(
                    ExifIFD0Directory.class
            );
            if (directory != null
                    && directory.containsTag(ExifIFD0Directory.TAG_ORIENTATION)) {
                return directory.getInt(ExifIFD0Directory.TAG_ORIENTATION);
            }
        } catch (Exception ignored) {
            // Orientation metadata is optional. Decoding the pixels already succeeded.
        }
        return 1;
    }

    BufferedImage orientNormalizeAndResize(
            BufferedImage source,
            int orientation,
            int targetLongSide
    ) {
        int sourceWidth = source.getWidth();
        int sourceHeight = source.getHeight();
        boolean swapDimensions = orientation >= 5 && orientation <= 8;
        int orientedWidth = swapDimensions ? sourceHeight : sourceWidth;
        int orientedHeight = swapDimensions ? sourceWidth : sourceHeight;
        double resizeRatio = Math.min(
                1.0,
                (double) targetLongSide
                        / Math.max(orientedWidth, orientedHeight)
        );
        int targetWidth = Math.max(
                1,
                (int) Math.round(orientedWidth * resizeRatio)
        );
        int targetHeight = Math.max(
                1,
                (int) Math.round(orientedHeight * resizeRatio)
        );

        BufferedImage target = new BufferedImage(
                targetWidth,
                targetHeight,
                BufferedImage.TYPE_INT_RGB
        );
        Graphics2D graphics = target.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, targetWidth, targetHeight);
            graphics.setRenderingHint(
                    RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BICUBIC
            );
            AffineTransform transform = AffineTransform.getScaleInstance(
                    (double) targetWidth / orientedWidth,
                    (double) targetHeight / orientedHeight
            );
            transform.concatenate(orientationTransform(
                            orientation,
                            sourceWidth,
                            sourceHeight
                    )
            );
            graphics.drawImage(source, transform, null);
        } finally {
            graphics.dispose();
        }
        return target;
    }

    private AffineTransform orientationTransform(
            int orientation,
            int width,
            int height
    ) {
        return switch (orientation) {
            case 2 -> new AffineTransform(-1, 0, 0, 1, width, 0);
            case 3 -> new AffineTransform(-1, 0, 0, -1, width, height);
            case 4 -> new AffineTransform(1, 0, 0, -1, 0, height);
            case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
            case 6 -> new AffineTransform(0, 1, -1, 0, height, 0);
            case 7 -> new AffineTransform(0, -1, -1, 0, height, width);
            case 8 -> new AffineTransform(0, -1, 1, 0, 0, width);
            default -> new AffineTransform();
        };
    }

    private BufferedImage resizeWithoutUpscaling(
            BufferedImage source,
            int targetLongSide
    ) throws IOException {
        int currentLongSide = Math.max(source.getWidth(), source.getHeight());
        if (currentLongSide <= targetLongSide) {
            return source;
        }

        double ratio = (double) targetLongSide / currentLongSide;
        int width = Math.max(1, (int) Math.round(source.getWidth() * ratio));
        int height = Math.max(1, (int) Math.round(source.getHeight() * ratio));
        return Thumbnails.of(source)
                .size(width, height)
                .keepAspectRatio(true)
                .asBufferedImage();
    }

    private byte[] encodeJpeg(BufferedImage image, float quality)
            throws IOException {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) {
            throw new IOException("JPEG writer is unavailable");
        }

        ImageWriter writer = writers.next();
        try (ByteArrayOutputStream output = new ByteArrayOutputStream();
             ImageOutputStream imageOutput = ImageIO.createImageOutputStream(output)) {
            writer.setOutput(imageOutput);
            ImageWriteParam params = writer.getDefaultWriteParam();
            params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            params.setCompressionQuality(quality);
            writer.write(null, new IIOImage(image, null, null), params);
            imageOutput.flush();
            return output.toByteArray();
        } finally {
            writer.dispose();
        }
    }

    private OptimizedImage optimized(
            byte[] bytes,
            BufferedImage image
    ) {
        return new OptimizedImage(
                bytes,
                "image/jpeg",
                image.getWidth(),
                image.getHeight(),
                bytes.length,
                sha256(bytes)
        );
    }

    private String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(bytes)
            );
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private List<CompressionStep> compressionSteps() {
        if (properties.targetLongSide() == 1280
                && properties.jpegQuality() == 0.85f) {
            return COMPRESSION_STEPS;
        }
        return List.of(
                new CompressionStep(
                        properties.targetLongSide(),
                        properties.jpegQuality()
                ),
                new CompressionStep(properties.targetLongSide(), 0.80f),
                new CompressionStep(properties.targetLongSide(), 0.75f),
                new CompressionStep(Math.min(1152, properties.targetLongSide()), 0.80f),
                new CompressionStep(Math.min(1024, properties.targetLongSide()), 0.80f)
        );
    }

    private String detectSignature(byte[] bytes) {
        if (bytes.length >= 3
                && (bytes[0] & 0xff) == 0xff
                && (bytes[1] & 0xff) == 0xd8
                && (bytes[2] & 0xff) == 0xff) {
            return "jpeg";
        }
        if (bytes.length >= 8
                && (bytes[0] & 0xff) == 0x89
                && bytes[1] == 0x50
                && bytes[2] == 0x4e
                && bytes[3] == 0x47
                && bytes[4] == 0x0d
                && bytes[5] == 0x0a
                && bytes[6] == 0x1a
                && bytes[7] == 0x0a) {
            return "png";
        }
        return null;
    }

    private boolean matchesFormat(String signatureFormat, String decodedFormat) {
        if ("jpeg".equals(signatureFormat)) {
            return decodedFormat.equals("jpeg") || decodedFormat.equals("jpg");
        }
        return signatureFormat.equals(decodedFormat);
    }

    private MealAnalysisException unsupportedFormat() {
        return error(HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "MEAL_IMAGE_UNSUPPORTED_FORMAT",
                "JPEG 또는 PNG 이미지만 등록할 수 있습니다.");
    }

    private MealAnalysisException error(
            HttpStatus status,
            String code,
            String message
    ) {
        return new MealAnalysisException(status, code, message);
    }

    private MealAnalysisException error(
            HttpStatus status,
            String code,
            String message,
            Throwable cause
    ) {
        return new MealAnalysisException(status, code, message, cause);
    }

    private record DecodedImage(BufferedImage image) {
    }

    private record CompressionStep(int longSide, float quality) {
    }
}
