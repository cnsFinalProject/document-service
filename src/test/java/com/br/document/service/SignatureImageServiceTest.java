package com.br.document.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.br.common.error.BusinessException;
import com.br.document.client.DocumentStorage;
import com.br.document.client.StoredFile;
import com.br.document.dto.SignatureImageRequest;
import com.br.document.dto.SignatureImageResponse;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.Base64;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class SignatureImageServiceTest {

    private static final String KEY = "contracts/42/v1/12.png";
    private static final int MB = 1024 * 1024;

    private final DocumentStorage storage = mock(DocumentStorage.class);
    private final SignatureImageService service = new SignatureImageService(storage);

    static Stream<Arguments> accepted() {
        return Stream.of(
                Arguments.of("3배 화면의 서명칸", image("png", 930, 336)),
                Arguments.of("가로세로 한도", image("png", 2000, 2000)),
                Arguments.of("용량 한도", Arrays.copyOf(image("png", 930, 336), MB)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("accepted")
    void 열리는_PNG는_받은_그대로_정해진_키에_넣는다(String name, byte[] png) {
        when(storage.putSignatureImage(KEY, png)).thenReturn(new StoredFile(KEY, "v-1", "sha"));

        assertThat(service.save(request(base64(png)))).isEqualTo(new SignatureImageResponse(KEY, "v-1"));
    }

    static Stream<Arguments> rejected() {
        byte[] png = image("png", 930, 336);
        byte[] broken = png.clone();
        for (int i = 60; i < 100; i++) {
            broken[i] ^= 0x55;
        }
        return Stream.of(
                Arguments.of("Base64가 아님", "data:image/png;base64," + base64(png), "읽을 수 없어요"),
                Arguments.of("뒤가 잘린 PNG", base64(Arrays.copyOf(png, png.length / 2)), "읽을 수 없어요"),
                Arguments.of("PNG 표시만 있음", base64(Arrays.copyOf(png, 8)), "읽을 수 없어요"),
                Arguments.of("가운데가 깨진 PNG", base64(broken), "읽을 수 없어요"),
                Arguments.of("JPEG", base64(image("jpg", 930, 336)), "읽을 수 없어요"),
                Arguments.of("1MB 넘음", base64(Arrays.copyOf(png, MB + 1)), "너무 커요"),
                Arguments.of("가로 2,000픽셀 넘음", base64(image("png", 2001, 1)), "너무 커요"),
                Arguments.of("세로 2,000픽셀 넘음", base64(image("png", 1, 2001)), "너무 커요"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rejected")
    void 열리지_않거나_한도를_넘으면_저장하지_않는다(String name, String image, String message) {
        assertThatThrownBy(() -> service.save(request(image)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining(message);
        verifyNoInteractions(storage);
    }

    private static SignatureImageRequest request(String image) {
        return new SignatureImageRequest(42L, 1, 12L, image);
    }

    private static String base64(byte[] bytes) {
        return Base64.getEncoder().encodeToString(bytes);
    }

    private static byte[] image(String format, int width, int height) {
        int type = format.equals("png") ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            ImageIO.write(new BufferedImage(width, height, type), format, out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }
}
