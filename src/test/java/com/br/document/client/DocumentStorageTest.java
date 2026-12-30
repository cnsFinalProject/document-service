package com.br.document.client;

import static java.time.temporal.ChronoUnit.MINUTES;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.br.document.SiloConfiguration;
import com.br.document.config.StorageConfig;
import com.br.document.config.StorageProperties;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import org.springframework.web.util.UriComponentsBuilder;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.ChecksumMode;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/** DB 없이 S3 연결만 띄워 Silo에 넣고 받는다 */
@SpringBootTest(classes = {StorageConfig.class, DocumentStorage.class}, webEnvironment = WebEnvironment.NONE)
@Import(SiloConfiguration.class)
class DocumentStorageTest {

    private static final String PDF = "application/pdf";
    private static final DateTimeFormatter AMZ_DATE = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmssX");

    @Autowired
    private DocumentStorage documentStorage;

    @Autowired
    private S3Client s3Client;

    @Autowired
    private S3Presigner s3Presigner;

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

    @Test
    void 버전_관리가_꺼진_버킷이면_예외를_던진다() {
        s3Client.createBucket(request -> request.bucket("versioning-off"));
        DocumentStorage storage = new DocumentStorage(s3Client, s3Presigner, new StorageProperties("versioning-off",
                properties.signatureBucket(), properties.region(), properties.presignTtl(), properties.endpoint(), null, null));

        assertThatThrownBy(() -> storage.put("contracts/1/original/TEST-3.pdf", bytes("abc"), PDF))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("버전 관리");
    }

    @Test
    void 주소로_받은_파일은_새_버전이_올라와도_그때_저장한_파일이다() throws Exception {
        String key = "contracts/1/original/TEST-3.pdf";
        StoredFile stored = documentStorage.put(key, bytes("abc"), PDF);
        documentStorage.put(key, bytes("newer"), PDF);

        PresignedUrl presigned = documentStorage.presign(stored.key(), stored.versionId());

        // 앱처럼 S3 자격 증명 없이 주소만으로 받는다
        try (HttpClient app = HttpClient.newHttpClient()) {
            HttpResponse<byte[]> response = app.send(
                    HttpRequest.newBuilder(URI.create(presigned.url())).build(), BodyHandlers.ofByteArray());
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).isEqualTo(bytes("abc"));
        }
    }

    @Test
    void 만료_시각은_주소에_적힌_서명_시각의_5분_뒤다() {
        PresignedUrl presigned = documentStorage.presign("contracts/1/original/TEST-4.pdf", "any-version");

        String signedAt = UriComponentsBuilder.fromUriString(presigned.url()).build()
                .getQueryParams().getFirst("X-Amz-Date");
        assertThat(presigned.url()).contains("X-Amz-Expires=300");
        assertThat(presigned.expiresAt())
                .isEqualTo(AMZ_DATE.parse(signedAt, Instant::from).plus(5, MINUTES));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " "})
    void 버전_ID가_비어_있으면_주소를_만들지_않는다(String versionId) {
        assertThatThrownBy(() -> documentStorage.presign("contracts/1/original/TEST-5.pdf", versionId))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 서명_그림은_서명_버킷에_넣고_다시_서명하면_나중_그림이_나온다() {
        String key = "contracts/1/v1/11.png";
        documentStorage.putSignatureImage(key, bytes("first"));

        StoredFile again = documentStorage.putSignatureImage(key, bytes("second"));

        ResponseBytes<GetObjectResponse> latest = s3Client.getObjectAsBytes(request -> request
                .bucket(properties.signatureBucket()).key(key));
        assertThat(latest.asByteArray()).isEqualTo(bytes("second"));
        assertThat(latest.response().versionId()).isEqualTo(again.versionId());
        assertThat(latest.response().contentType()).isEqualTo("image/png");
        // 차용증 버킷에는 들어가지 않는다
        assertThatThrownBy(() -> get(again)).isInstanceOf(S3Exception.class);
    }

    @Test
    void 약속의_원문과_서명_그림을_모든_버전까지_지우고_다른_파일은_남긴다() {
        documentStorage.put("contracts/4/original/TEST-6.pdf", bytes("first"), PDF);
        documentStorage.put("contracts/4/original/TEST-6.pdf", bytes("second"), PDF);
        documentStorage.put("contracts/4/original/TEST-7.pdf", bytes("other number"), PDF);
        documentStorage.putSignatureImage("contracts/4/v1/11.png", bytes("signature"));
        // 버전 없이 지운 흔적(삭제 표시)도 남기지 않는다
        s3Client.deleteObject(request -> request.bucket(properties.bucket()).key("contracts/4/original/TEST-7.pdf"));
        StoredFile signed = documentStorage.put("contracts/4/signed/TEST-6.pdf", bytes("signed"), PDF);
        StoredFile otherContract = documentStorage.put("contracts/42/original/TEST-8.pdf", bytes("other"), PDF);
        StoredFile otherSignature = documentStorage.putSignatureImage("contracts/42/v1/11.png", bytes("other"));

        documentStorage.deleteUnsigned(4L);

        assertThat(versionsAndMarkers(properties.bucket(), "contracts/4/original/")).isZero();
        assertThat(versionsAndMarkers(properties.signatureBucket(), "contracts/4/")).isZero();
        assertThat(get(signed).asByteArray()).isEqualTo(bytes("signed"));
        assertThat(get(otherContract).asByteArray()).isEqualTo(bytes("other"));
        assertThat(versionsAndMarkers(properties.signatureBucket(), otherSignature.key())).isOne();
    }

    @Test
    void 지울_파일이_없어도_오류가_아니다() {
        documentStorage.deleteUnsigned(999L);
        documentStorage.deleteUnsigned(999L);
    }

    private int versionsAndMarkers(String bucket, String prefix) {
        var listed = s3Client.listObjectVersions(request -> request.bucket(bucket).prefix(prefix));
        return listed.versions().size() + listed.deleteMarkers().size();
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
