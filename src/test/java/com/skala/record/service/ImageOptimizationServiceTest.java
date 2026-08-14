package com.skala.record.service;

import com.skala.record.config.MealImageProperties;
import com.skala.record.dto.OptimizedImage;
import com.skala.record.exception.MealAnalysisException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ImageOptimizationServiceTest {

    private ImageOptimizationService service;

    @BeforeEach
    void setUp() {
        service = new ImageOptimizationService(new MealImageProperties(
                10 * 1024 * 1024,
                16_000_000,
                320,
                1280,
                0.85f,
                2 * 1024 * 1024,
                Path.of("build/test-meal-images")
        ));
    }

    @Test
    void resizesLargeJpegWithoutChangingAspectRatio() throws Exception {
        byte[] jpeg = imageBytes(2000, 1000, BufferedImage.TYPE_INT_RGB, "jpeg");
        MockMultipartFile file = new MockMultipartFile(
                "image",
                "meal.jpg",
                "image/jpeg",
                jpeg
        );

        OptimizedImage result = service.validateAndOptimize(file);

        assertThat(result.mimeType()).isEqualTo("image/jpeg");
        assertThat(result.width()).isEqualTo(1280);
        assertThat(result.height()).isEqualTo(640);
        assertThat(result.sizeBytes()).isLessThanOrEqualTo(2 * 1024 * 1024);
        assertThat(result.sha256()).hasSize(64);
        assertThat(result.bytes()[0] & 0xff).isEqualTo(0xff);
        assertThat(result.bytes()[1] & 0xff).isEqualTo(0xd8);
    }

    @Test
    void calculatesSubsamplingBeforeDecodingHighResolutionImage() {
        assertThat(service.calculateSubsampling(4032, 3024)).isEqualTo(3);
        assertThat(service.calculateSubsampling(2000, 1000)).isEqualTo(1);
    }

    @Test
    void rejectsExcessivePixelCountBeforeDecoding() {
        assertThatThrownBy(() -> service.validateDimensions(5000, 4000))
                .isInstanceOfSatisfying(MealAnalysisException.class, exception ->
                        assertThat(exception.code())
                                .isEqualTo("MEAL_IMAGE_TOO_MANY_PIXELS")
                );
    }

    @Test
    void rotatesAndResizesInSingleRgbBuffer() {
        BufferedImage source = new BufferedImage(
                2000,
                1000,
                BufferedImage.TYPE_INT_RGB
        );

        BufferedImage result = service.orientNormalizeAndResize(
                source,
                6,
                1280
        );

        assertThat(result.getWidth()).isEqualTo(640);
        assertThat(result.getHeight()).isEqualTo(1280);
        assertThat(result.getType()).isEqualTo(BufferedImage.TYPE_INT_RGB);
    }

    @Test
    void convertsTransparentPngToJpegWithoutUpscaling() throws Exception {
        byte[] png = imageBytes(640, 480, BufferedImage.TYPE_INT_ARGB, "png");
        MockMultipartFile file = new MockMultipartFile(
                "image",
                "meal.png",
                "image/png",
                png
        );

        OptimizedImage result = service.validateAndOptimize(file);

        assertThat(result.width()).isEqualTo(640);
        assertThat(result.height()).isEqualTo(480);
        assertThat(result.mimeType()).isEqualTo("image/jpeg");
    }

    @Test
    void rejectsEmptyFile() {
        MockMultipartFile file = new MockMultipartFile(
                "image",
                "empty.jpg",
                "image/jpeg",
                new byte[0]
        );

        assertThatThrownBy(() -> service.validateAndOptimize(file))
                .isInstanceOfSatisfying(MealAnalysisException.class, exception ->
                        assertThat(exception.code()).isEqualTo("MEAL_IMAGE_EMPTY")
                );
    }

    @Test
    void rejectsSpoofedMimeType() {
        MockMultipartFile file = new MockMultipartFile(
                "image",
                "fake.jpg",
                "image/jpeg",
                "not-an-image".getBytes()
        );

        assertThatThrownBy(() -> service.validateAndOptimize(file))
                .isInstanceOfSatisfying(MealAnalysisException.class, exception ->
                        assertThat(exception.code())
                                .isEqualTo("MEAL_IMAGE_UNSUPPORTED_FORMAT")
                );
    }

    @Test
    void rejectsImageWithTooShortSide() throws Exception {
        byte[] jpeg = imageBytes(800, 200, BufferedImage.TYPE_INT_RGB, "jpeg");
        MockMultipartFile file = new MockMultipartFile(
                "image",
                "wide.jpg",
                "image/jpeg",
                jpeg
        );

        assertThatThrownBy(() -> service.validateAndOptimize(file))
                .isInstanceOfSatisfying(MealAnalysisException.class, exception ->
                        assertThat(exception.code())
                                .isEqualTo("MEAL_IMAGE_INVALID_DIMENSION")
                );
    }

    private byte[] imageBytes(
            int width,
            int height,
            int type,
            String format
    ) throws Exception {
        BufferedImage image = new BufferedImage(width, height, type);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(new Color(240, 210, 160, type == BufferedImage.TYPE_INT_ARGB ? 130 : 255));
            graphics.fillRect(0, 0, width, height);
            graphics.setColor(new Color(90, 130, 60));
            graphics.fillOval(width / 4, height / 4, width / 2, height / 2);
        } finally {
            graphics.dispose();
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, format, output);
        return output.toByteArray();
    }
}
