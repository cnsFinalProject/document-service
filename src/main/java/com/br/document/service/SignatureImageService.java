package com.br.document.service;

import com.br.common.error.BusinessException;
import com.br.common.error.CommonErrorCode;
import com.br.document.client.DocumentStorage;
import com.br.document.client.StoredFile;
import com.br.document.dto.SignatureImageRequest;
import com.br.document.dto.SignatureImageResponse;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** 손서명 그림을 S3에 넣는다(INT-DOC-02). DB에는 적지 않고, 차용증 PDF를 만들 때 같은 키로 찾는다. */
@Slf4j
@Service
@RequiredArgsConstructor
public class SignatureImageService {

    private static final int MAX_BYTES = 1024 * 1024;
    private static final int MAX_PIXELS = 2000;

    private final DocumentStorage storage;

    public SignatureImageResponse save(SignatureImageRequest request) {
        byte[] png = decode(request.image());
        requireReadable(png);

        String key = "contracts/%d/v%d/%d.png".formatted(request.contractId(), request.version(), request.userId());
        StoredFile file = storage.putSignatureImage(key, png);
        log.info("서명 그림을 저장함 contractId={} version={} userId={}",
                request.contractId(), request.version(), request.userId());
        return new SignatureImageResponse(file.key(), file.versionId());
    }

    private static byte[] decode(String image) {
        try {
            return Base64.getDecoder().decode(image);
        } catch (IllegalArgumentException e) {
            throw unreadable();
        }
    }

    /** 깨진 그림을 PDF에 넣으면 오류 없이 서명만 빠진다. 서명한 사람이 화면 앞에 있을 때 막으려고 끝까지 열어 본다 */
    private static void requireReadable(byte[] png) {
        if (png.length > MAX_BYTES) {
            throw tooLarge();
        }
        ImageReader reader = ImageIO.getImageReadersByFormatName("png").next();
        // ImageIO의 기본 스트림은 임시 파일을 만든다. 서명이 디스크에 남지 않게 메모리에서만 읽는다
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(png))) {
            reader.setInput(input, true, true);
            // 용량이 작아도 픽셀이 많으면 열 때 메모리를 수백 MB 쓰므로 크기부터 본다
            if (reader.getWidth(0) > MAX_PIXELS || reader.getHeight(0) > MAX_PIXELS) {
                throw tooLarge();
            }
            reader.read(0);
        } catch (BusinessException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            // 깨진 자리에 따라 IOException이 아닌 예외도 나온다
            throw unreadable();
        } finally {
            reader.dispose();
        }
    }

    private static BusinessException tooLarge() {
        return new BusinessException(CommonErrorCode.VALIDATION_FAILED, "서명 그림이 너무 커요.", Map.of());
    }

    private static BusinessException unreadable() {
        return new BusinessException(CommonErrorCode.VALIDATION_FAILED, "서명 그림을 읽을 수 없어요. 다시 서명해 주세요.", Map.of());
    }
}
