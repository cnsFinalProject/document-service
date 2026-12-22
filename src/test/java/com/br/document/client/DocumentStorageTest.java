package com.br.document.client;

import static org.assertj.core.api.Assertions.assertThat;

import com.br.document.SiloConfiguration;
import com.br.document.config.StorageConfig;
import com.br.document.config.StorageProperties;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.ChecksumMode;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;

/** DB 없이 S3 연결만 띄워 Silo에 넣고 받는다 */
@SpringBootTest(classes = {StorageConfig.class, DocumentStorage.class}, webEnvironment = WebEnvironment.NONE)
@Import(SiloConfiguration.class)
class DocumentStorageTest {

    private static final String PDF = "application/pdf";

    @Autowired
    private DocumentStorage documentStorage;

    @Autowired
    private S3Client s3Client;

    @Autowired
    private StorageProperties properties;

    @Test
    void 넣은_바이트를_그대로_다시_받고_지문이_맞다() {
        StoredFile stored = documentStorage.put("contracts/1/original/TEST-1.pdf", bytes("abc"), PDF);

        // "abc"의 SHA-256으로 널리 알려진 값
        assertThat(stored.sha256()).isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        ResponseBytes<GetObjectResponse> saved = get(stored);
        assertThat(saved.asByteArray()).isEqualTo(bytes("abc"));
        assertThat(saved.response().contentType()).isEqualTo(PDF);
        // S3도 같은 지문을 받아 검사했다
        assertThat(saved.response().checksumSHA256()).isEqualTo("ungWv48Bz+pBQUDeXa4iI7ADYaOWF3qctBD/YfIAFa0=");
    }

    @Test
    void 같은_키에_다시_넣으면_새_버전이_쌓이고_옛_버전도_남는다() {
        String key = "contracts/1/original/TEST-2.pdf";

        StoredFile first = documentStorage.put(key, bytes("first"), PDF);
        StoredFile second = documentStorage.put(key, bytes("second"), PDF);

        assertThat(second.key()).isEqualTo(first.key());
        assertThat(second.versionId()).isNotEqualTo(first.versionId());
        assertThat(get(first).asByteArray()).isEqualTo(bytes("first"));
        assertThat(get(second).asByteArray()).isEqualTo(bytes("second"));
    }

    private ResponseBytes<GetObjectResponse> get(StoredFile stored) {
        return s3Client.getObjectAsBytes(request -> request
                .bucket(properties.bucket())
                .key(stored.key())
                .versionId(stored.versionId())
                .checksumMode(ChecksumMode.ENABLED));
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
